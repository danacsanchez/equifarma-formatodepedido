package mx.equifarma;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;

@Component
public class SeedDataLoader implements CommandLineRunner {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    @Value("${equifarma.seed-path:../runtime-data/seed.json}")
    private String seedPath;

    public SeedDataLoader(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    @Override
    public void run(String... args) throws Exception {
        seedPaymentMethods();
        long existingClients = jdbc.queryForObject("SELECT COUNT(*) FROM clients", Long.class);
        if (existingClients > 0) {
            System.out.printf("Datos fuente ya cargados: %,d clientes. Se conserva la base local.%n", existingClients);
            return;
        }

        Path path = Path.of(seedPath).toAbsolutePath().normalize();
        if (!Files.exists(path)) {
            System.out.printf("No se encontró %s. Ejecuta python scripts/import_sources.py desde la raíz del proyecto.%n", path);
            return;
        }

        JsonNode root = mapper.readTree(path.toFile());
        for (JsonNode agent : root.path("agents")) {
            jdbc.update("INSERT INTO agents(code, name, branch, unclassified) VALUES(?,?,?,?)",
                    text(agent, "code"), text(agent, "name"), text(agent, "branch"), agent.path("unclassified").asBoolean(false));
        }
        for (JsonNode client : root.path("clients")) {
            jdbc.update("INSERT INTO clients(id, name, rfc, agent_code, search_key) VALUES(?,?,?,?,?)",
                    text(client, "id"), text(client, "name"), nullableText(client, "rfc"),
                    text(client, "agentCode"), text(client, "searchKey"));
        }
        for (JsonNode item : root.path("catalog")) {
            jdbc.update("""
                    INSERT INTO catalog_items(source_id, barcode, description, brand, reference_text, price_list, tax_type, source_page, search_key)
                    VALUES(?,?,?,?,?,?,?,?,?)
                    """,
                    text(item, "sourceId"), nullableText(item, "barcode"), text(item, "description"),
                    nullableText(item, "brand"), nullableText(item, "reference"), decimal(item, "priceList"),
                    nullableText(item, "taxType"), item.path("sourcePage").asInt(), text(item, "searchKey"));
        }
        JsonNode report = root.path("importReport");
        System.out.printf("Importación local: %,d clientes, %,d agentes, %,d artículos (PDF %d páginas).%n",
                jdbc.queryForObject("SELECT COUNT(*) FROM clients", Long.class),
                jdbc.queryForObject("SELECT COUNT(*) FROM agents", Long.class),
                jdbc.queryForObject("SELECT COUNT(*) FROM catalog_items", Long.class), report.path("pdfPages").asInt());
    }

    private void seedPaymentMethods() {
        String[][] methods = {
                {"EFECTIVO", "Efectivo"}, {"TRANSFERENCIA", "Transferencia"},
                {"TARJETA_DEBITO", "Tarjeta de débito"}, {"TARJETA_CREDITO", "Tarjeta de crédito"},
                {"CHEQUE", "Cheque"}
        };
        for (String[] method : methods) {
            jdbc.update("MERGE INTO payment_methods(code, name, active) KEY(code) VALUES(?,?,TRUE)", method[0], method[1]);
        }
    }

    private static String text(JsonNode node, String field) {
        return node.path(field).asText("");
    }

    private static String nullableText(JsonNode node, String field) {
        String value = text(node, field).trim();
        return value.isEmpty() ? null : value;
    }

    private static BigDecimal decimal(JsonNode node, String field) {
        String value = nullableText(node, field);
        return value == null ? null : new BigDecimal(value);
    }
}
