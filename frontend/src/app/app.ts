import { CommonModule } from '@angular/common';
import { ChangeDetectorRef, Component, OnInit, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { finalize, switchMap } from 'rxjs';

interface Agent {
  code: string;
  name: string;
  branch: string | null;
  client_count: number;
}

interface Client {
  id: string;
  name: string;
  rfc: string | null;
  agent_code: string;
}

interface CatalogItem {
  id: number;
  barcode: string | null;
  description: string;
  brand: string | null;
  reference_text: string | null;
  price_list: number | null;
  tax_type: string | null;
  source_page: number;
}

interface OrderLine {
  catalogItemId: number | null;
  description: string;
  brand: string;
  barcode?: string | null;
  priceList?: number | null;
  quantity: number | null;
  sourceType: 'CATALOGO' | 'LIBRE';
}

interface OrderSummary {
  id: string;
  folio: string | null;
  client_name: string | null;
  payment_condition: string | null;
  status: string;
  created_at: string;
  total: number | null;
  amount_pending: boolean;
}

interface SavedOrder {
  id: string;
  folio: string | null;
  agent_code: string;
  client_id: string | null;
  client_name_snapshot: string | null;
  payment_condition: string | null;
  payment_method_code: string | null;
  shipping_mode: string | null;
  observations: string | null;
  status: string;
  lines: Array<{
    catalog_item_id: number | null;
    description: string | null;
    brand: string | null;
    barcode: string | null;
    unit_price: number | null;
    quantity: number | null;
    source_type: string;
  }>;
}

@Component({
  selector: 'app-root',
  imports: [CommonModule, FormsModule],
  templateUrl: './app.html',
  styleUrl: './app.css',
})
export class App implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly changeDetector = inject(ChangeDetectorRef);

  agents: Agent[] = [];
  clients: Client[] = [];
  catalogResults: CatalogItem[] = [];
  paymentMethods: Array<{ code: string; name: string }> = [];
  orders: OrderSummary[] = [];
  selectedAgentCode = '';
  selectedClient: Client | null = null;
  clientQuery = '';
  catalogQuery = '';
  paymentCondition = '';
  paymentMethodCode = '';
  shippingMode = '';
  observations = 'FACTURAS MENORES A $2,000.00';
  lines: OrderLine[] = [];
  currentOrderId: string | null = null;
  currentFolio: string | null = null;
  orderStatus = 'BORRADOR';
  clientCount = 0;
  catalogCount = 0;
  busy = false;
  loading = true;
  clientSearchBusy = false;
  catalogSearchBusy = false;
  errors: string[] = [];
  notice = '';
  clientTimer: ReturnType<typeof setTimeout> | undefined;
  catalogTimer: ReturnType<typeof setTimeout> | undefined;

  readonly today = new Intl.DateTimeFormat('es-MX', {
    dateStyle: 'full',
    timeStyle: 'short',
  }).format(new Date());

  ngOnInit(): void {
    this.http.get<{ clients: number; catalogItems: number }>('/api/health').subscribe({
      next: (health) => {
        this.clientCount = health.clients;
        this.catalogCount = health.catalogItems;
        this.changeDetector.detectChanges();
      },
      error: () => {
        this.notice = 'No se pudo conectar con el API local.';
        this.changeDetector.detectChanges();
      },
    });
    this.http.get<Agent[]>('/api/agents').subscribe({
      next: (agents) => {
        this.agents = agents;
        this.loading = false;
        if (agents.length) this.selectedAgentCode = agents[0].code;
        this.loadOrders();
        this.changeDetector.detectChanges();
      },
      error: () => {
        this.loading = false;
        this.errors = ['No se pudo cargar la lista de agentes. Revisa que el API local esté iniciado.'];
        this.changeDetector.detectChanges();
      },
    });
    this.http.get<Array<{ code: string; name: string }>>('/api/payment-methods').subscribe({
      next: (methods) => {
        this.paymentMethods = methods;
        this.changeDetector.detectChanges();
      },
    });
  }

  get selectedAgent(): Agent | undefined {
    return this.agents.find((agent) => agent.code === this.selectedAgentCode);
  }

  onAgentChange(): void {
    this.selectedClient = null;
    this.clientQuery = '';
    this.clients = [];
    this.loadOrders();
  }

  onClientInput(value: string): void {
    this.clientQuery = value;
    this.selectedClient = null;
    this.errors = this.errors.filter((error) => !error.toLowerCase().includes('cliente'));
    if (this.clientTimer) clearTimeout(this.clientTimer);
    if (!this.selectedAgentCode || value.trim().length < 2) {
      this.clients = [];
      return;
    }
    this.clientSearchBusy = true;
    this.changeDetector.detectChanges();
    this.clientTimer = setTimeout(() => {
      this.http
        .get<Client[]>('/api/clients', {
          params: { agentCode: this.selectedAgentCode, query: value.trim(), limit: 12 },
        })
        .pipe(finalize(() => {
          this.clientSearchBusy = false;
          this.changeDetector.detectChanges();
        }))
        .subscribe({
          next: (clients) => {
            this.clients = clients;
            this.changeDetector.detectChanges();
          },
          error: () => {
            this.clients = [];
            this.changeDetector.detectChanges();
          },
        });
    }, 250);
  }

  chooseClient(client: Client): void {
    this.selectedClient = client;
    this.clientQuery = `${client.id} — ${client.name}`;
    this.clients = [];
    this.errors = this.errors.filter((error) => !error.toLowerCase().includes('cliente'));
  }

  clearClient(): void {
    this.selectedClient = null;
    this.clientQuery = '';
    this.clients = [];
  }

  setPaymentCondition(condition: string): void {
    this.paymentCondition = condition;
    if (condition === 'CREDITO') this.paymentMethodCode = '';
    this.errors = this.errors.filter((error) => !error.toLowerCase().includes('pago'));
  }

  onCatalogInput(value: string): void {
    this.catalogQuery = value;
    if (this.catalogTimer) clearTimeout(this.catalogTimer);
    if (value.trim().length < 2) {
      this.catalogResults = [];
      return;
    }
    this.catalogSearchBusy = true;
    this.changeDetector.detectChanges();
    this.catalogTimer = setTimeout(() => {
      this.http
        .get<CatalogItem[]>('/api/catalog', { params: { query: value.trim(), limit: 15 } })
        .pipe(finalize(() => {
          this.catalogSearchBusy = false;
          this.changeDetector.detectChanges();
        }))
        .subscribe({
          next: (items) => {
            this.catalogResults = items;
            this.changeDetector.detectChanges();
          },
          error: () => {
            this.catalogResults = [];
            this.changeDetector.detectChanges();
          },
        });
    }, 250);
  }

  addCatalogItem(item: CatalogItem): void {
    this.lines.push({
      catalogItemId: item.id,
      description: item.description,
      brand: item.brand ?? '',
      barcode: item.barcode,
      priceList: item.price_list,
      quantity: 1,
      sourceType: 'CATALOGO',
    });
    this.catalogQuery = '';
    this.catalogResults = [];
    this.errors = this.errors.filter((error) => !error.toLowerCase().includes('artículo'));
  }

  addManualLine(): void {
    this.lines.push({
      catalogItemId: null,
      description: '',
      brand: '',
      quantity: 1,
      sourceType: 'LIBRE',
    });
  }

  removeLine(index: number): void {
    this.lines.splice(index, 1);
  }

  lineAmount(line: OrderLine): number | null {
    if (line.priceList == null || line.quantity == null || line.quantity <= 0) return null;
    return line.priceList * line.quantity;
  }

  validateForm(): void {
    this.errors = this.clientSideErrors();
    this.notice = this.errors.length ? '' : 'Los campos visibles están completos. La validación final se ejecuta también en el servidor.';
  }

  saveDraft(): void {
    this.submitOrder(false);
  }

  confirmOrder(): void {
    this.submitOrder(true);
  }

  submitOrder(confirm: boolean): void {
    this.errors = [];
    this.notice = '';
    if (!this.selectedAgentCode) {
      this.errors = ['Selecciona un agente para el pedido.'];
      return;
    }
    const payload = {
      agentCode: this.selectedAgentCode,
      clientId: this.selectedClient?.id ?? null,
      paymentCondition: this.paymentCondition || null,
      paymentMethodCode: this.paymentCondition === 'CREDITO' ? null : this.paymentMethodCode || null,
      shippingMode: this.shippingMode,
      observations: this.observations,
      lines: this.lines.map((line) => ({
        catalogItemId: line.catalogItemId,
        description: line.sourceType === 'LIBRE' ? line.description : null,
        brand: line.sourceType === 'LIBRE' ? line.brand : null,
        quantity: line.quantity,
      })),
    };
    const save$ = this.currentOrderId
      ? this.http.put<SavedOrder>(`/api/orders/${this.currentOrderId}`, payload)
      : this.http.post<SavedOrder>('/api/orders', payload);
    this.busy = true;
    save$
      .pipe(
        switchMap((saved) => {
          this.currentOrderId = saved.id;
          this.orderStatus = saved.status;
          if (confirm) return this.http.post<SavedOrder>(`/api/orders/${saved.id}/confirm`, {});
          return this.http.get<SavedOrder>(`/api/orders/${saved.id}`);
        }),
        finalize(() => {
          this.busy = false;
          this.changeDetector.detectChanges();
        }),
      )
      .subscribe({
        next: (saved) => {
          this.currentOrderId = saved.id;
          this.currentFolio = saved.folio;
          this.orderStatus = saved.status;
          this.errors = [];
          this.notice = confirm
            ? `Pedido confirmado. Folio ${saved.folio}.`
            : 'Borrador guardado en esta computadora.';
          this.loadOrders();
          this.changeDetector.detectChanges();
        },
        error: (error: HttpErrorResponse) => {
          const serverErrors = error.error?.errors;
          this.errors = Array.isArray(serverErrors)
            ? serverErrors
            : [error.error?.message || 'No se pudo guardar el pedido. Revisa los campos e intenta de nuevo.'];
          this.orderStatus = 'BORRADOR';
          this.changeDetector.detectChanges();
        },
      });
  }

  editOrder(order: OrderSummary): void {
    this.http.get<SavedOrder>(`/api/orders/${order.id}`).subscribe({
      next: (saved) => {
        if (saved.status !== 'DRAFT') {
          this.notice = `El pedido ${saved.folio || ''} está confirmado y no se puede editar.`;
          return;
        }
        this.currentOrderId = saved.id;
        this.currentFolio = saved.folio;
        this.orderStatus = saved.status;
        this.selectedAgentCode = saved.agent_code;
        this.loadOrders();
        this.paymentCondition = saved.payment_condition || '';
        this.paymentMethodCode = saved.payment_method_code || '';
        this.shippingMode = saved.shipping_mode || '';
        this.observations = saved.observations ?? '';
        this.lines = saved.lines.map((line) => ({
          catalogItemId: line.catalog_item_id,
          description: line.description || '',
          brand: line.brand || '',
          barcode: line.barcode,
          priceList: line.unit_price,
          quantity: line.quantity,
          sourceType: line.source_type === 'CATALOGO' ? 'CATALOGO' : 'LIBRE',
        }));
        if (saved.client_id) {
          this.http
            .get<Client[]>('/api/clients', { params: { agentCode: saved.agent_code, query: saved.client_id, limit: 1 } })
            .subscribe({ next: (clients) => clients[0] && this.chooseClient(clients[0]) });
        } else {
          this.clearClient();
        }
        this.errors = [];
        this.notice = 'Borrador abierto para continuar.';
        this.changeDetector.detectChanges();
        window.scrollTo({ top: 0, behavior: 'smooth' });
      },
      error: () => {
        this.errors = ['No se pudo abrir el pedido.'];
        this.changeDetector.detectChanges();
      },
    });
  }

  newOrder(): void {
    this.currentOrderId = null;
    this.currentFolio = null;
    this.orderStatus = 'BORRADOR';
    this.clearClient();
    this.paymentCondition = '';
    this.paymentMethodCode = '';
    this.shippingMode = '';
    this.observations = 'FACTURAS MENORES A $2,000.00';
    this.lines = [];
    this.errors = [];
    this.notice = '';
  }

  loadOrders(): void {
    if (!this.selectedAgentCode) return;
    this.http.get<OrderSummary[]>('/api/orders', { params: { agentCode: this.selectedAgentCode } }).subscribe({
      next: (orders) => {
        this.orders = orders;
        this.changeDetector.detectChanges();
      },
      error: () => {
        this.orders = [];
        this.changeDetector.detectChanges();
      },
    });
  }

  formatMoney(value: number | null | undefined): string {
    if (value == null) return 'Pendiente';
    return new Intl.NumberFormat('es-MX', { style: 'currency', currency: 'MXN' }).format(value);
  }

  formatDate(value: string): string {
    return new Intl.DateTimeFormat('es-MX', { dateStyle: 'short', timeStyle: 'short' }).format(new Date(value));
  }

  statusLabel(status: string): string {
    return status === 'CONFIRMED' ? 'Confirmado' : 'Borrador';
  }

  private clientSideErrors(): string[] {
    const errors: string[] = [];
    if (!this.selectedClient) errors.push('Selecciona un cliente válido.');
    if (!this.paymentCondition) errors.push('Selecciona la condición de pago.');
    if (this.paymentCondition === 'CONTADO' && !this.paymentMethodCode) errors.push('Selecciona un método de pago para contado.');
    if (!this.shippingMode.trim()) errors.push('Indica el modo de envío.');
    if (!this.lines.length) errors.push('Agrega al menos un artículo.');
    this.lines.forEach((line, index) => {
      if (line.quantity == null || !Number.isInteger(line.quantity) || line.quantity <= 0) {
        errors.push(`La cantidad del renglón ${index + 1} debe ser un entero mayor a cero.`);
      }
      if (line.sourceType === 'LIBRE' && !line.description.trim()) {
        errors.push(`Escribe la descripción del artículo no catalogado en el renglón ${index + 1}.`);
      }
    });
    return errors;
  }
}
