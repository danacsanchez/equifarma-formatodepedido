package mx.equifarma;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.*;

@RestController
@RequestMapping("/api")
public class ApiController {
    private static final ZoneId LOCAL_ZONE = ZoneId.of("America/Mexico_City");
    private static final Set<String> CONDITIONS = Set.of("CONTADO", "CREDITO");
    private static final Set<String> PAYMENT_METHODS = Set.of(
            "EFECTIVO", "TRANSFERENCIA", "TARJETA_DEBITO", "TARJETA_CREDITO", "CHEQUE");

    private final JdbcTemplate jdbc;
    private final OrderExportService orderExportService;

    public ApiController(JdbcTemplate jdbc, OrderExportService orderExportService) {
        this.jdbc = jdbc;
        this.orderExportService = orderExportService;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of(
                "status", "ok",
                "clients", jdbc.queryForObject("SELECT COUNT(*) FROM clients", Long.class),
                "agents", jdbc.queryForObject("SELECT COUNT(*) FROM agents WHERE unclassified = FALSE", Long.class),
                "catalogItems", jdbc.queryForObject("SELECT COUNT(*) FROM catalog_items", Long.class),
                "orders", jdbc.queryForObject("SELECT COUNT(*) FROM orders", Long.class));
    }

    @GetMapping("/agents")
    public List<Map<String, Object>> agents() {
        return jdbc.queryForList("""
                SELECT a.code, a.name, a.branch, a.unclassified,
                       (SELECT COUNT(*) FROM clients c WHERE c.agent_code = a.code) AS client_count
                FROM agents a WHERE a.unclassified = FALSE ORDER BY LENGTH(a.code), a.code, a.name
                """);
    }

    @GetMapping("/clients")
    public List<Map<String, Object>> clients(
            @RequestParam String agentCode,
            @RequestParam(defaultValue = "") String query,
            @RequestParam(defaultValue = "30") int limit) {
        String agent = agentCode.trim();
        requireAgent(agent);
        String key = normalize(query);
        int boundedLimit = Math.max(1, Math.min(limit, 50));
        return jdbc.queryForList("""
                SELECT id, name, rfc, agent_code
                FROM clients
                WHERE agent_code = ? AND (? = '' OR POSITION(? IN search_key) > 0)
                ORDER BY name
                LIMIT ?
                """, agent, key, key, boundedLimit);
    }

    @GetMapping("/catalog")
    public List<Map<String, Object>> catalog(
            @RequestParam(defaultValue = "") String query,
            @RequestParam(defaultValue = "20") int limit) {
        String key = normalize(query);
        int boundedLimit = Math.max(1, Math.min(limit, 40));
        return jdbc.queryForList("""
                SELECT id, barcode, description, brand, reference_text, price_list, tax_type, source_page
                FROM catalog_items
                WHERE (? = '' OR POSITION(? IN search_key) > 0)
                ORDER BY CASE WHEN ? = '' THEN id ELSE 0 END, description
                LIMIT ?
                """, key, key, key, boundedLimit);
    }

    @GetMapping("/payment-methods")
    public List<Map<String, Object>> paymentMethods() {
        return jdbc.queryForList("SELECT code, name FROM payment_methods WHERE active = TRUE ORDER BY name");
    }

    @GetMapping("/orders")
    public List<Map<String, Object>> orders(@RequestParam String agentCode) {
        requireAgent(agentCode.trim());
        return jdbc.queryForList("""
                SELECT id, folio, client_name_snapshot AS client_name, payment_condition,
                       status, created_at, confirmed_at, total, amount_pending
                FROM orders WHERE agent_code = ? ORDER BY created_at DESC LIMIT 100
                """, agentCode.trim());
    }

    @GetMapping("/orders/{id}")
    public Map<String, Object> order(@PathVariable String id) {
        return orderView(id);
    }

    @GetMapping(value = "/orders/{id}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> orderPdf(@PathVariable String id) {
        byte[] content = orderExportService.pdf(id);
        return exportResponse(id, "pdf", MediaType.APPLICATION_PDF, content);
    }

    @GetMapping(value = "/orders/{id}/xlsx",
            produces = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    public ResponseEntity<byte[]> orderXlsx(@PathVariable String id) {
        byte[] content = orderExportService.xlsx(id);
        return exportResponse(id, "xlsx",
                MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"), content);
    }

    private ResponseEntity<byte[]> exportResponse(String id, String extension, MediaType mediaType, byte[] content) {
        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"pedido-" + id + "." + extension + "\"")
                .body(content);
    }

    @PostMapping("/orders")
    @Transactional
    public Map<String, Object> createDraft(@RequestBody OrderRequest request) {
        return saveDraft(null, request);
    }

    @PutMapping("/orders/{id}")
    @Transactional
    public Map<String, Object> updateDraft(@PathVariable String id, @RequestBody OrderRequest request) {
        return saveDraft(id, request);
    }

    @PostMapping("/orders/{id}/confirm")
    @Transactional
    public Map<String, Object> confirm(@PathVariable String id) {
        Map<String, Object> order = requiredOrder(id);
        if (!"DRAFT".equals(order.get("status"))) {
            throw new DomainException(HttpStatus.CONFLICT, "Solo se pueden confirmar borradores.");
        }

        List<String> errors = validateForConfirmation(id, order);
        if (!errors.isEmpty()) {
            throw new BusinessValidationException(errors);
        }

        Totals totals = calculateTotals(id);
        long folioNumber = jdbc.queryForObject("SELECT NEXT VALUE FOR equifarma_folio_seq", Long.class);
        String folio = "PED-" + LocalDate.now(LOCAL_ZONE).getYear() + "-" + String.format("%06d", folioNumber);
        OffsetDateTime confirmedAt = OffsetDateTime.now(LOCAL_ZONE);
        jdbc.update("""
                UPDATE orders SET status='CONFIRMED', folio=?, confirmed_at=?, subtotal=?, tax_total=?, total=?, amount_pending=?
                WHERE id=?
                """, folio, confirmedAt, totals.complete() ? totals.subtotal() : null,
                totals.complete() ? totals.tax() : null, totals.complete() ? totals.total() : null,
                !totals.complete(), id);
        return orderView(id);
    }

    private Map<String, Object> saveDraft(String orderId, OrderRequest request) {
        String agentCode = value(request.agentCode());
        requireAgent(agentCode);
        if (orderId != null) {
            Map<String, Object> existing = requiredOrder(orderId);
            if (!"DRAFT".equals(existing.get("status"))) {
                throw new DomainException(HttpStatus.CONFLICT, "El pedido ya no es un borrador editable.");
            }
            if (!agentCode.equals(existing.get("agent_code"))) {
                throw new DomainException(HttpStatus.FORBIDDEN, "No se puede reasignar un borrador desde esta pantalla.");
            }
        }

        String clientId = nullable(request.clientId());
        String clientName = null;
        if (clientId != null) {
            List<Map<String, Object>> matches = jdbc.queryForList(
                    "SELECT id, name FROM clients WHERE id=? AND agent_code=?", clientId, agentCode);
            if (matches.isEmpty()) {
                throw new DomainException(HttpStatus.BAD_REQUEST, "El cliente no pertenece al agente seleccionado.");
            }
            clientName = String.valueOf(matches.getFirst().get("name"));
        }

        String condition = nullable(request.paymentCondition());
        if (condition != null) {
            condition = condition.toUpperCase(Locale.ROOT);
            if (!CONDITIONS.contains(condition)) {
                throw new DomainException(HttpStatus.BAD_REQUEST, "La condición de pago no es válida.");
            }
        }
        String paymentMethod = nullable(request.paymentMethodCode());
        if ("CREDITO".equals(condition)) {
            paymentMethod = null;
        } else if (paymentMethod != null && !PAYMENT_METHODS.contains(paymentMethod)) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "El método de pago no es válido.");
        }

        String agentName = jdbc.queryForObject("SELECT name FROM agents WHERE code=?", String.class, agentCode);
        String id = orderId == null ? UUID.randomUUID().toString() : orderId;
        OffsetDateTime now = OffsetDateTime.now(LOCAL_ZONE);
        if (orderId == null) {
            jdbc.update("""
                    INSERT INTO orders(id, agent_code, client_id, client_name_snapshot, agent_name_snapshot,
                       payment_condition, payment_method_code, shipping_mode, observations, status, created_at, amount_pending)
                    VALUES(?,?,?,?,?,?,?,?,?,'DRAFT',?,TRUE)
                    """, id, agentCode, clientId, clientName, agentName, condition, paymentMethod,
                    nullable(request.shippingMode()), request.observations(), now);
        } else {
            jdbc.update("""
                    UPDATE orders SET client_id=?, client_name_snapshot=?, payment_condition=?, payment_method_code=?,
                       shipping_mode=?, observations=? WHERE id=?
                    """, clientId, clientName, condition, paymentMethod,
                    nullable(request.shippingMode()), request.observations(), id);
            jdbc.update("DELETE FROM order_lines WHERE order_id=?", id);
        }
        saveLines(id, request.lines());
        return orderView(id);
    }

    private void saveLines(String orderId, List<LineRequest> requestedLines) {
        if (requestedLines == null) return;
        int lineNo = 0;
        for (LineRequest line : requestedLines) {
            if (line == null) continue;
            Long catalogId = line.catalogItemId();
            String description = nullable(line.description());
            String brand = nullable(line.brand());
            Integer quantity = line.quantity();
            if (catalogId == null && description == null && quantity == null) continue;

            String sourceType;
            String barcode = null;
            String reference = null;
            BigDecimal price = null;
            String taxType = null;
            if (catalogId != null) {
                List<Map<String, Object>> productRows = jdbc.queryForList("""
                        SELECT barcode, description, brand, reference_text, price_list, tax_type
                        FROM catalog_items WHERE id=?
                        """, catalogId);
                if (productRows.isEmpty()) {
                    throw new DomainException(HttpStatus.BAD_REQUEST, "Uno de los artículos ya no está en el catálogo.");
                }
                Map<String, Object> product = productRows.getFirst();
                sourceType = "CATALOGO";
                description = String.valueOf(product.get("description"));
                brand = product.get("brand") == null ? null : String.valueOf(product.get("brand"));
                barcode = product.get("barcode") == null ? null : String.valueOf(product.get("barcode"));
                reference = product.get("reference_text") == null ? null : String.valueOf(product.get("reference_text"));
                price = (BigDecimal) product.get("price_list");
                taxType = product.get("tax_type") == null ? null : String.valueOf(product.get("tax_type"));
            } else {
                sourceType = "LIBRE";
            }
            BigDecimal lineTotal = price != null && quantity != null && quantity > 0
                    ? price.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP) : null;
            jdbc.update("""
                    INSERT INTO order_lines(order_id, line_number, source_type, catalog_item_id, description,
                       brand, barcode, reference_text, quantity, unit_price, tax_type, line_total)
                    VALUES(?,?,?,?,?,?,?,?,?,?,?,?)
                    """, orderId, ++lineNo, sourceType, catalogId, description, brand, barcode, reference,
                    quantity, price, taxType, lineTotal);
        }
    }

    private List<String> validateForConfirmation(String id, Map<String, Object> order) {
        List<String> errors = new ArrayList<>();
        Object clientId = order.get("client_id");
        if (clientId == null) {
            errors.add("Selecciona un cliente válido.");
        } else {
            Integer ownsClient = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM clients WHERE id=? AND agent_code=?",
                    Integer.class, String.valueOf(clientId), String.valueOf(order.get("agent_code")));
            if (ownsClient == null || ownsClient == 0) errors.add("El cliente no está asignado al agente del pedido.");
        }

        String condition = order.get("payment_condition") == null ? "" : String.valueOf(order.get("payment_condition"));
        if (!CONDITIONS.contains(condition)) errors.add("Selecciona la condición de pago.");
        String method = order.get("payment_method_code") == null ? null : String.valueOf(order.get("payment_method_code"));
        if ("CONTADO".equals(condition) && (method == null || !PAYMENT_METHODS.contains(method))) {
            errors.add("Selecciona un método de pago para contado.");
        }
        if ("CREDITO".equals(condition) && method != null) errors.add("Crédito debe guardar el método de pago vacío.");
        if (nullable(order.get("shipping_mode")) == null) errors.add("Indica el modo de envío.");

        List<Map<String, Object>> lines = jdbc.queryForList("""
                SELECT line_number, source_type, description, quantity FROM order_lines WHERE order_id=? ORDER BY line_number
                """, id);
        if (lines.isEmpty()) errors.add("Agrega al menos un artículo.");
        for (Map<String, Object> line : lines) {
            int number = ((Number) line.get("line_number")).intValue();
            Object quantity = line.get("quantity");
            if (!(quantity instanceof Number) || ((Number) quantity).intValue() <= 0) {
                errors.add("La cantidad del renglón " + number + " debe ser un entero mayor a cero.");
            }
            if ("LIBRE".equals(line.get("source_type")) && nullable(line.get("description")) == null) {
                errors.add("Escribe la descripción del artículo no catalogado en el renglón " + number + ".");
            }
        }
        return errors;
    }

    private Totals calculateTotals(String orderId) {
        List<Map<String, Object>> lines = jdbc.queryForList("""
                SELECT quantity, unit_price, tax_type FROM order_lines WHERE order_id=? ORDER BY line_number
                """, orderId);
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal tax = BigDecimal.ZERO;
        boolean complete = !lines.isEmpty();
        for (Map<String, Object> line : lines) {
            Integer quantity = (Integer) line.get("quantity");
            BigDecimal unitPrice = (BigDecimal) line.get("unit_price");
            String taxType = line.get("tax_type") == null ? null : String.valueOf(line.get("tax_type"));
            if (quantity == null || quantity <= 0 || unitPrice == null || taxType == null) {
                complete = false;
                continue;
            }
            BigDecimal base = unitPrice.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);
            subtotal = subtotal.add(base);
            BigDecimal lineTax = switch (taxType) {
                case "TASA_0", "EXENTO" -> BigDecimal.ZERO;
                case "TASA_16" -> base.multiply(new BigDecimal("0.16")).setScale(2, RoundingMode.HALF_UP);
                default -> {
                    complete = false;
                    yield BigDecimal.ZERO;
                }
            };
            tax = tax.add(lineTax);
        }
        subtotal = subtotal.setScale(2, RoundingMode.HALF_UP);
        tax = tax.setScale(2, RoundingMode.HALF_UP);
        return new Totals(subtotal, tax, subtotal.add(tax).setScale(2, RoundingMode.HALF_UP), complete);
    }

    private Map<String, Object> orderView(String id) {
        Map<String, Object> order = requiredOrder(id);
        order.put("lines", jdbc.queryForList("""
                SELECT line_number, source_type, catalog_item_id, description, brand, barcode,
                       reference_text, quantity, unit_price, tax_type, line_total
                FROM order_lines WHERE order_id=? ORDER BY line_number
                """, id));
        return order;
    }

    private Map<String, Object> requiredOrder(String id) {
        List<Map<String, Object>> matches = jdbc.queryForList("""
                SELECT id, folio, agent_code, client_id, client_name_snapshot, agent_name_snapshot,
                       payment_condition, payment_method_code, shipping_mode, observations, status,
                       created_at, confirmed_at, subtotal, tax_total, total, amount_pending
                FROM orders WHERE id=?
                """, id);
        if (matches.isEmpty()) throw new DomainException(HttpStatus.NOT_FOUND, "No se encontró el pedido.");
        return matches.getFirst();
    }

    private void requireAgent(String code) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM agents WHERE code=? AND unclassified=FALSE", Integer.class, code);
        if (count == null || count == 0) throw new DomainException(HttpStatus.BAD_REQUEST, "Selecciona un agente válido.");
    }

    private static String normalize(String value) {
        String trimmed = value == null ? "" : value.trim();
        return Normalizer.normalize(trimmed, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toUpperCase(Locale.ROOT);
    }

    private static String value(String value) {
        return value == null ? "" : value.trim();
    }

    private static String nullable(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }

    private static String nullable(Object value) {
        return value == null || value.toString().trim().isEmpty() ? null : value.toString().trim();
    }

    public record OrderRequest(String agentCode, String clientId, String paymentCondition,
                               String paymentMethodCode, String shippingMode, String observations,
                               List<LineRequest> lines) {}

    public record LineRequest(Long catalogItemId, String description, String brand, Integer quantity) {}

    private record Totals(BigDecimal subtotal, BigDecimal tax, BigDecimal total, boolean complete) {}
}
