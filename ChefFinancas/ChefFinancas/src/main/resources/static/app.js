const money = new Intl.NumberFormat("pt-BR", { style: "currency", currency: "BRL" });
const isStandalone = window.location.protocol === "file:";
const storageKeys = { sales: "cheffinancas.vendas", clients: "cheffinancas.clientes", expenses: "cheffinancas.despesas" };
const paymentLabels = { DINHEIRO: "Dinheiro", PIX: "Pix", CARTAO: "Cartão", A_PRAZO: "Na nota" };
const expenseCategoryLabels = {
  INGREDIENTES: "Ingredientes", EMBALAGENS: "Embalagens", COMBUSTIVEL: "Combustível / entregas",
  CONTAS: "Contas", EQUIPAMENTOS: "Equipamentos", OUTROS: "Outros"
};
const fallbackProducts = [
  { id: 1, nome: "Marmita padrão", categoria: "MARMITA", preco: 20 },
  { id: 2, nome: "Marmita Feijoada", categoria: "MARMITA", preco: 25 },
  { id: 3, nome: "Pudim", categoria: "SOBREMESA", preco: 15 },
  { id: 4, nome: "Bolo de pote", categoria: "SOBREMESA", preco: 15 },
  { id: 5, nome: "Mousse de maracujá", categoria: "SOBREMESA", preco: 7 },
  { id: 6, nome: "Refrigerante em lata", categoria: "BEBIDA", preco: 7 },
  { id: 7, nome: "Refrigerante 1L", categoria: "BEBIDA", preco: 9 },
  { id: 8, nome: "Refrigerante 2L", categoria: "BEBIDA", preco: 12 },
  { id: 9, nome: "Coca-Cola 2L", categoria: "BEBIDA", preco: 15 },
  { id: 10, nome: "Suco de goiaba", categoria: "BEBIDA", preco: 7 },
  { id: 11, nome: "Suco de manga", categoria: "BEBIDA", preco: 7 }
];
const saleForm = document.querySelector("#sale-form");
const saleDialog = document.querySelector("#sale-dialog");
const paymentDialog = document.querySelector("#payment-dialog");
const paymentForm = document.querySelector("#payment-form");
const expenseDialog = document.querySelector("#expense-dialog");
const expenseForm = document.querySelector("#expense-form");
let cachedSales = [];
let cachedClients = [];
let cachedProducts = [];
let cachedExpenses = [];
let reportPeriod = "day";

function localDateValue(date = new Date()) {
  const offset = date.getTimezoneOffset() * 60000;
  return new Date(date.getTime() - offset).toISOString().slice(0, 10);
}

function localDateTimeValue(dateValue = localDateValue()) {
  const now = new Date();
  const pad = (part) => String(part).padStart(2, "0");
  return `${dateValue}T${pad(now.getHours())}:${pad(now.getMinutes())}:${pad(now.getSeconds())}`;
}

function escapeHtml(value) {
  return String(value).replace(/[&<>"']/g, (character) => ({
    "&": "&amp;", "<": "&lt;", ">": "&gt;", "\"": "&quot;", "'": "&#39;"
  })[character]);
}

async function request(url, options = {}) {
  const response = await fetch(url, {
    ...options,
    headers: { "Content-Type": "application/json", ...options.headers }
  });
  const body = await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(body.erro || "Não foi possível concluir a operação.");
  return body;
}

function readLocal(key) {
  return JSON.parse(localStorage.getItem(key) || "[]");
}

function saveLocal(key, value) {
  localStorage.setItem(key, JSON.stringify(value));
}

async function loadSales() {
  return isStandalone ? readLocal(storageKeys.sales) : request("/api/vendas");
}

async function loadClients() {
  return isStandalone ? readLocal(storageKeys.clients) : request("/api/clientes");
}

async function loadExpenses() {
  return isStandalone ? readLocal(storageKeys.expenses) : request("/api/despesas");
}

function expenseCents(expense) {
  return Math.round(Number(expense.valor) * 100);
}

function expenseMethodLabel(expense) {
  return expense.formaPagamento ? paymentLabels[expense.formaPagamento] : "Não informada";
}

async function loadProducts() {
  return isStandalone ? fallbackProducts : request("/api/produtos");
}

function addLocalClient(name) {
  const clients = readLocal(storageKeys.clients);
  if (!clients.some((client) => client.localeCompare(name, "pt-BR", { sensitivity: "base" }) === 0)) {
    clients.push(name.trim());
    clients.sort((left, right) => left.localeCompare(right, "pt-BR"));
    saveLocal(storageKeys.clients, clients);
  }
}

function saleDate(sale) {
  return String(sale.realizadaEm || sale.dataVenda || "").slice(0, 10);
}

function paymentDate(payment) {
  return String(payment.realizadoEm || "").slice(0, 10);
}

function isNoteSale(sale) {
  return sale.formaPagamento === "A_PRAZO" || (!sale.formaPagamento && !(sale.pagamentos || []).length && Number(sale.valorTotal) > 0);
}

function saleTotalCents(sale) {
  return Math.round(Number(sale.valorTotal) * 100);
}

function totalPaidCents(sale) {
  return (sale.pagamentos || [])
    .reduce((total, payment) => total + Math.round(Number(payment.valor) * 100), 0);
}

function currentBalanceCents(sale) {
  return Math.max(0, saleTotalCents(sale) - totalPaidCents(sale));
}

function dayRange(dateValue) {
  return { start: dateValue, end: dateValue };
}

function reportDateRange() {
  if (reportPeriod === "month") {
    const [year, month] = document.querySelector("#report-month").value.split("-").map(Number);
    const start = `${year}-${String(month).padStart(2, "0")}-01`;
    const end = localDateValue(new Date(year, month, 0));
    return { start, end };
  }
  const reference = new Date(`${document.querySelector("#report-date").value}T12:00:00`);
  const start = new Date(reference);
  const end = new Date(reference);
  if (reportPeriod === "week") {
    start.setDate(start.getDate() - ((start.getDay() + 6) % 7));
    end.setTime(start.getTime());
    end.setDate(start.getDate() + 6);
  } else if (reportPeriod === "month") {
    start.setDate(1);
    end.setMonth(end.getMonth() + 1, 0);
  }
  return { start: localDateValue(start), end: localDateValue(end) };
}

function dateLabel(dateValue, options = { day: "numeric", month: "long", year: "numeric" }) {
  return new Intl.DateTimeFormat("pt-BR", options).format(new Date(`${dateValue}T12:00:00`));
}

function formatSalePayment(sale) {
  const balance = currentBalanceCents(sale);
  const methods = [...new Set((sale.pagamentos || [])
    .map((payment) => paymentLabels[payment.formaPagamento]))];
  if (sale.formaPagamento === "A_PRAZO") {
    if (balance === 0 && methods.length) return `Quitada via ${methods.join(", ")}`;
    if (methods.length) return `Parcial na nota (${methods.join(", ")})`;
    return "Na nota";
  }
  if (balance > 0) return methods.length ? `${methods.join(", ")} + nota` : "Na nota";
  return methods.join(", ") || paymentLabels[sale.formaPagamento] || "Na nota";
}

function receiptOrigin(sale) {
  if (!isNoteSale(sale)) return "Venda paga no ato";
  const purchaseDate = dateLabel(saleDate(sale), { day: "2-digit", month: "2-digit", year: "numeric" });
  return `Quitação de nota (compra ${purchaseDate})`;
}

function receiptRow(sale, payment) {
  const originClass = isNoteSale(sale) ? "note-origin" : "sale-origin";
  return `<tr><td>${dateLabel(paymentDate(payment), { day: "2-digit", month: "2-digit", year: "numeric" })}</td><td>${escapeHtml(sale.cliente)}</td><td>${escapeHtml(paymentLabels[payment.formaPagamento])}</td><td class="align-right">${money.format(Number(payment.valor))}</td><td><span class="origin-tag ${originClass}">${escapeHtml(receiptOrigin(sale))}</span></td></tr>`;
}

function matchesReportMethod(sale, method) {
  if (method === "TODAS") return true;
  return sale.formaPagamento === method || (sale.pagamentos || []).some((payment) => payment.formaPagamento === method);
}

function financialStatus(sale) {
  const paid = (sale.pagamentos || []).reduce((total, payment) => total + Math.round(Number(payment.valor) * 100), 0);
  const open = currentBalanceCents(sale);
  if (open === 0) return { value: "PAGA", label: "Paga", open, paid };
  if (paid > 0) return { value: "PARCIAL", label: "Parcial", open, paid };
  return { value: "ABERTA", label: "Em aberto", open, paid };
}

function matchesReportStatus(sale, statusFilter) {
  return statusFilter === "TODAS" || financialStatus(sale).value === statusFilter;
}

// Regime de caixa: o caixa do dia soma apenas os pagamentos efetivados na data,
// não a data da venda. Vendas "na nota" entram no caixa do dia em que forem quitadas.
// As saídas (despesas) pagas na data são subtraídas para chegar ao saldo do dia.
function cashTotalsFor(referenceDate) {
  const entries = { DINHEIRO: 0, PIX: 0, CARTAO: 0 };
  const exits = { DINHEIRO: 0, PIX: 0, CARTAO: 0, SEM_FORMA: 0 };
  for (const sale of cachedSales) {
    for (const payment of sale.pagamentos || []) {
      if (paymentDate(payment) === referenceDate && Object.hasOwn(entries, payment.formaPagamento)) {
        entries[payment.formaPagamento] += Math.round(Number(payment.valor) * 100);
      }
    }
  }
  for (const expense of cachedExpenses) {
    if (expense.data !== referenceDate) continue;
    const key = Object.hasOwn(exits, expense.formaPagamento) ? expense.formaPagamento : "SEM_FORMA";
    exits[key] += expenseCents(expense);
  }
  return { entries, exits };
}

function renderCashTotals({ entries, exits }) {
  const received = Object.values(entries).reduce((total, amount) => total + amount, 0);
  const spent = Object.values(exits).reduce((total, amount) => total + amount, 0);
  const balance = received - spent;
  document.querySelector("#total-received").textContent = money.format(received / 100);
  document.querySelector("#total-expenses").textContent = money.format(spent / 100);
  document.querySelector("#day-balance").textContent = money.format(balance / 100);
  document.querySelector("#balance-card").classList.toggle("is-negative", balance < 0);
  const methods = [
    ["DINHEIRO", "#cash-total", "#cash-detail", "Entradas em espécie"],
    ["PIX", "#pix-total", "#pix-detail", "Transferências recebidas"],
    ["CARTAO", "#card-total", "#card-detail", "Débito e crédito"]
  ];
  for (const [method, valueSelector, detailSelector, defaultText] of methods) {
    document.querySelector(valueSelector).textContent = money.format(entries[method] / 100);
    document.querySelector(detailSelector).textContent = exits[method] > 0
      ? `Saídas: ${money.format(exits[method] / 100)}`
      : defaultText;
  }
}

async function syncCashTotalsFromServer(referenceDate) {
  if (isStandalone) return;
  try {
    const summary = await request(`/api/resumo?data=${encodeURIComponent(referenceDate)}`);
    if (document.querySelector("#dashboard-date").value !== referenceDate) return;
    const cents = (value) => Math.round(Number(value || 0) * 100);
    const byMethod = summary.porFormaPagamento || {};
    const exitsByMethod = summary.saidasPorFormaPagamento || {};
    renderCashTotals({
      entries: { DINHEIRO: cents(byMethod.DINHEIRO), PIX: cents(byMethod.PIX), CARTAO: cents(byMethod.CARTAO) },
      exits: {
        DINHEIRO: cents(exitsByMethod.DINHEIRO), PIX: cents(exitsByMethod.PIX), CARTAO: cents(exitsByMethod.CARTAO),
        SEM_FORMA: cents(summary.saidasSemFormaInformada)
      }
    });
  } catch (error) {
    console.warn("Resumo do caixa indisponível; usando o cálculo local.", error);
  }
}

function expenseRow(expense, { withDate = false, withDelete = false } = {}) {
  const dateCell = withDate ? `<td>${dateLabel(expense.data, { day: "2-digit", month: "2-digit", year: "numeric" })}</td>` : "";
  const deleteCell = withDelete
    ? `<td class="action-column"><button class="delete-sale delete-expense" type="button" data-id="${escapeHtml(expense.id)}" aria-label="Excluir saída ${escapeHtml(expense.descricao)}" title="Excluir saída">×</button></td>`
    : "";
  return `<tr>${dateCell}<td>${escapeHtml(expense.descricao)}</td><td><span class="expense-tag">${escapeHtml(expenseCategoryLabels[expense.categoria] || expense.categoria)}</span></td><td>${escapeHtml(expenseMethodLabel(expense))}</td><td class="align-right expense-value">− ${money.format(expenseCents(expense) / 100)}</td>${deleteCell}</tr>`;
}

function renderDashboard() {
  const referenceDate = document.querySelector("#dashboard-date").value;
  const range = dayRange(referenceDate);
  renderCashTotals(cashTotalsFor(referenceDate));
  syncCashTotalsFromServer(referenceDate);

  const sales = cachedSales.filter((sale) => saleDate(sale) === referenceDate)
    .sort((left, right) => String(right.realizadaEm).localeCompare(String(left.realizadaEm)));
  document.querySelector("#sales-count").textContent = `${sales.length} ${sales.length === 1 ? "venda" : "vendas"}`;
  document.querySelector("#sales-list").innerHTML = sales.length
    ? sales.map((sale) => {
      const currentBalance = currentBalanceCents(sale);
      const quantityLabel = sale.quantidade > 0 ? sale.quantidade : "—";
      return `<tr><td>${escapeHtml(sale.cliente)}</td><td>${quantityLabel}</td><td><span class="payment-tag${currentBalance > 0 ? " due" : ""}">${escapeHtml(formatSalePayment(sale))}</span></td><td class="align-right">${money.format(saleTotalCents(sale) / 100)}</td><td class="action-column"><button class="delete-sale" type="button" data-id="${sale.id}" aria-label="Excluir compra de ${escapeHtml(sale.cliente)}" title="Excluir compra">×</button></td></tr>`;
    }).join("")
    : '<tr><td class="empty-state" colspan="5">Nenhuma venda nesta data.</td></tr>';

  const dailyPayments = cachedSales.flatMap((sale) => (sale.pagamentos || [])
    .filter((payment) => paymentDate(payment) === referenceDate)
    .map((payment) => ({ sale, payment })));
  document.querySelector("#daily-receipts-count").textContent = `${dailyPayments.length} ${dailyPayments.length === 1 ? "recebimento" : "recebimentos"}`;
  document.querySelector("#daily-payments-list").innerHTML = dailyPayments.length
    ? dailyPayments.map(({ sale, payment }) => receiptRow(sale, payment)).join("")
    : '<tr><td class="empty-state" colspan="5">Nenhum recebimento nesta data.</td></tr>';

  const debts = cachedSales.filter((sale) => isNoteSale(sale)
    && saleDate(sale) <= range.end && currentBalanceCents(sale) > 0);
  const openTotal = debts.reduce((total, sale) => total + currentBalanceCents(sale), 0);
  document.querySelector("#debt-total").textContent = money.format(openTotal / 100);
  document.querySelector("#debt-list").innerHTML = debts.length
    ? debts.map((sale) => `<div class="debt-item"><div class="debt-person"><strong>${escapeHtml(sale.cliente)}</strong><span>Saldo ${money.format(currentBalanceCents(sale) / 100)}</span></div><button class="receive-button" type="button" data-id="${sale.id}" data-name="${escapeHtml(sale.cliente)}" data-balance="${currentBalanceCents(sale) / 100}" data-sale-date="${saleDate(sale)}">Receber</button></div>`).join("")
    : '<p class="empty-state">Tudo em dia por aqui.</p>';
  const dailyExpenses = cachedExpenses.filter((expense) => expense.data === referenceDate);
  document.querySelector("#daily-expenses-count").textContent = `${dailyExpenses.length} ${dailyExpenses.length === 1 ? "saída" : "saídas"}`;
  document.querySelector("#daily-expenses-list").innerHTML = dailyExpenses.length
    ? dailyExpenses.map((expense) => expenseRow(expense, { withDelete: true })).join("")
    : '<tr><td class="empty-state" colspan="5">Nenhuma saída nesta data.</td></tr>';
  document.querySelector("#dashboard-caption").textContent = `Entradas, saídas e saldo em ${dateLabel(referenceDate)}.`;
}

function renderReport() {
  const range = reportDateRange();
  const methodFilter = document.querySelector("#report-method").value;
  const statusFilter = document.querySelector("#report-status").value;
  const salesThroughEnd = cachedSales.filter((sale) => saleDate(sale) <= range.end
    && matchesReportMethod(sale, methodFilter)
    && matchesReportStatus(sale, statusFilter));
  const salesInPeriod = salesThroughEnd.filter((sale) => saleDate(sale) >= range.start);
  const totalSold = salesInPeriod.reduce((total, sale) => total + saleTotalCents(sale), 0);
  const noteSalesInPeriod = cachedSales.filter((sale) => isNoteSale(sale)
    && saleDate(sale) >= range.start && saleDate(sale) <= range.end);
  const noteSalesTotal = noteSalesInPeriod.reduce((total, sale) => total + saleTotalCents(sale), 0);
  const reportPayments = cachedSales.flatMap((sale) => (sale.pagamentos || [])
    .filter((payment) => paymentDate(payment) >= range.start && paymentDate(payment) <= range.end)
    .filter((payment) => methodFilter === "TODAS"
      || (methodFilter === "A_PRAZO" ? isNoteSale(sale) : payment.formaPagamento === methodFilter))
    .filter(() => matchesReportStatus(sale, statusFilter))
    .map((payment) => ({ sale, payment })));
  const receivedInPeriod = reportPayments.reduce((total, { payment }) => total + Math.round(Number(payment.valor) * 100), 0);
  const openTotal = salesThroughEnd.filter(isNoteSale)
    .reduce((total, sale) => total + currentBalanceCents(sale), 0);

  document.querySelector("#report-sales-total").textContent = money.format(totalSold / 100);
  document.querySelector("#report-received-total").textContent = money.format(receivedInPeriod / 100);
  const reportExpenses = cachedExpenses
    .filter((expense) => expense.data >= range.start && expense.data <= range.end)
    .filter((expense) => methodFilter === "TODAS" || expense.formaPagamento === methodFilter)
    .sort((left, right) => right.data.localeCompare(left.data));
  const expensesInPeriod = reportExpenses.reduce((total, expense) => total + expenseCents(expense), 0);
  const periodBalance = receivedInPeriod - expensesInPeriod;
  document.querySelector("#report-expenses-total").textContent = money.format(expensesInPeriod / 100);
  document.querySelector("#report-expenses-sum").textContent = money.format(expensesInPeriod / 100);
  document.querySelector("#report-balance-total").textContent = money.format(periodBalance / 100);
  document.querySelector("#report-balance-card").classList.toggle("is-negative", periodBalance < 0);
  document.querySelector("#report-expenses-count").textContent = `${reportExpenses.length} ${reportExpenses.length === 1 ? "saída" : "saídas"}`;
  document.querySelector("#report-expenses-list").innerHTML = reportExpenses.length
    ? reportExpenses.map((expense) => expenseRow(expense, { withDate: true })).join("")
    : '<tr><td class="empty-state" colspan="5">Nenhuma saída corresponde aos filtros neste período.</td></tr>';
  document.querySelector("#report-outstanding-total").textContent = money.format(openTotal / 100);
  document.querySelector("#report-count").textContent = `${salesInPeriod.length} ${salesInPeriod.length === 1 ? "venda" : "vendas"}`;
  document.querySelector("#report-note-count").textContent = `${noteSalesInPeriod.length} ${noteSalesInPeriod.length === 1 ? "compra" : "compras"}`;
  document.querySelector("#report-note-total").textContent = money.format(noteSalesTotal / 100);
  const periodLabel = reportPeriod === "day"
    ? dateLabel(range.start)
    : reportPeriod === "month"
      ? dateLabel(range.start, { month: "long", year: "numeric" })
      : `${dateLabel(range.start)} a ${dateLabel(range.end)}`;
  document.querySelector("#report-caption").textContent = `${periodLabel}. Recebimentos e saídas são contabilizados pela data em que foram pagos; situação e saldo em aberto refletem o estado atual.`;
  document.querySelector("#report-notes-list").innerHTML = noteSalesInPeriod.length
    ? noteSalesInPeriod.sort((left, right) => saleDate(right).localeCompare(saleDate(left)))
      .map((sale) => `<tr><td>${dateLabel(saleDate(sale), { day: "2-digit", month: "2-digit", year: "numeric" })}</td><td>${escapeHtml(sale.cliente)}</td><td class="align-right">${money.format(saleTotalCents(sale) / 100)}</td></tr>`).join("")
    : '<tr><td class="empty-state" colspan="3">Nenhuma compra na nota neste período.</td></tr>';
  document.querySelector("#report-sales-list").innerHTML = salesInPeriod.length
    ? salesInPeriod.sort((left, right) => saleDate(right).localeCompare(saleDate(left)))
      .map((sale) => {
        const status = financialStatus(sale);
        return `<tr><td>${dateLabel(saleDate(sale), { day: "numeric", month: "short", year: "numeric" })}</td><td>${escapeHtml(sale.cliente)}</td><td>${escapeHtml(formatSalePayment(sale))}</td><td class="align-right">${money.format(saleTotalCents(sale) / 100)}</td><td class="align-right">${money.format(status.paid / 100)}</td><td class="align-right"><span class="report-status${status.open ? " open" : ""}">${money.format(status.open / 100)}</span></td><td><span class="report-status${status.value === "PAGA" ? "" : " open"}">${status.label}</span></td></tr>`;
      }).join("")
    : '<tr><td class="empty-state" colspan="7">Nenhuma venda corresponde aos filtros neste período.</td></tr>';
  document.querySelector("#report-receipts-count").textContent = `${reportPayments.length} ${reportPayments.length === 1 ? "recebimento" : "recebimentos"}`;
  document.querySelector("#report-payments-list").innerHTML = reportPayments.length
    ? reportPayments.map(({ sale, payment }) => receiptRow(sale, payment)).join("")
    : '<tr><td class="empty-state" colspan="5">Nenhum recebimento corresponde aos filtros neste período.</td></tr>';
}

function renderClients() {
  const customers = new Map();
  for (const name of cachedClients) {
    const key = name.toLocaleLowerCase("pt-BR");
    if (!customers.has(key)) customers.set(key, { name, sales: [] });
  }
  for (const sale of cachedSales) {
    const key = sale.cliente.toLocaleLowerCase("pt-BR");
    if (!customers.has(key)) customers.set(key, { name: sale.cliente, sales: [] });
    customers.get(key).sales.push(sale);
  }
  const query = document.querySelector("#client-search").value.trim().toLocaleLowerCase("pt-BR");
  const filtered = [...customers.values()].filter((customer) => customer.name.toLocaleLowerCase("pt-BR").includes(query))
    .sort((left, right) => left.name.localeCompare(right.name, "pt-BR"));
  document.querySelector("#clients-count").textContent = `${filtered.length} ${filtered.length === 1 ? "cliente" : "clientes"}`;
  document.querySelector("#clients-list").innerHTML = filtered.length
    ? filtered.map((customer) => {
      const spent = customer.sales.reduce((total, sale) => total + saleTotalCents(sale), 0);
      const open = customer.sales.reduce((total, sale) => total + currentBalanceCents(sale), 0);
      return `<tr><td>${escapeHtml(customer.name)}</td><td class="align-right">${customer.sales.length}</td><td class="align-right">${money.format(spent / 100)}</td><td class="align-right">${money.format(open / 100)}</td></tr>`;
    }).join("")
    : `<tr><td class="empty-state" colspan="4">${query ? "Nenhum cliente encontrado." : "Nenhum cliente cadastrado ainda."}</td></tr>`;
  document.querySelector("#client-options").innerHTML = [...customers.values()]
    .sort((left, right) => left.name.localeCompare(right.name, "pt-BR"))
    .map((customer) => `<option value="${escapeHtml(customer.name)}"></option>`).join("");
}

async function refreshData() {
  const [sales, clients, products, expenses] = await Promise.all([loadSales(), loadClients(), loadProducts(), loadExpenses()]);
  cachedSales = sales;
  cachedExpenses = expenses;
  cachedClients = [...new Set([...clients, ...sales.map((sale) => sale.cliente)])];
  cachedProducts = products;
  renderDashboard();
  renderReport();
  renderClients();
}

function addSaleItemRow() {
  const row = document.createElement("div");
  row.className = "sale-item-row";
  row.innerHTML = `<label class="field item-product"><span>Produto</span><select class="product-select" required><option value="">Selecione</option></select></label><label class="field item-quantity"><span>Qtd.</span><input class="product-quantity" type="number" min="1" step="1" value="1" required></label><label class="field item-discount"><span>Desconto/un.</span><input class="product-discount" type="number" min="0" step="0.01" value="0"></label><div class="item-price-wrap"><span>PREÇO UNITÁRIO</span><output class="item-price">R$ 0,00</output></div><button class="remove-item-button" type="button" title="Remover produto" aria-label="Remover produto">×</button>`;
  const select = row.querySelector(".product-select");
  const categories = [...new Set(cachedProducts.map((product) => product.categoria))];
  select.innerHTML += categories.map((category) => {
    const products = cachedProducts.filter((product) => product.categoria === category);
    const options = products.map((product) => `<option value="${product.id}">${escapeHtml(product.nome)}</option>`).join("");
    return `<optgroup label="${escapeHtml(categoryLabel(category))}">${options}</optgroup>`;
  }).join("");
  row.addEventListener("input", updateOrderTotal);
  select.addEventListener("change", updateOrderTotal);
  row.querySelector(".remove-item-button").addEventListener("click", () => {
    row.remove();
    updateOrderTotal();
  });
  document.querySelector("#sale-items").append(row);
  updateOrderTotal();
}

function categoryLabel(category) {
  return { MARMITA: "Marmitas", SOBREMESA: "Sobremesas", BEBIDA: "Bebidas" }[category] || category;
}

function getSaleItems() {
  const rows = [...document.querySelectorAll(".sale-item-row")];
  if (!rows.length) throw new Error("Adicione ao menos um produto à venda.");
  return rows.map((row) => {
    const productId = Number(row.querySelector(".product-select").value);
    const product = cachedProducts.find((item) => item.id === productId);
    const quantity = Number(row.querySelector(".product-quantity").value);
    const discount = Number(row.querySelector(".product-discount").value || 0);
    if (!product) throw new Error("Selecione um produto em cada linha adicionada.");
    if (!Number.isInteger(quantity) || quantity < 1) throw new Error("A quantidade deve ser pelo menos 1.");
    if (!Number.isFinite(discount) || discount < 0 || discount > Number(product.preco)) {
      throw new Error(`O desconto de ${product.nome} não pode ultrapassar o preço unitário.`);
    }
    return {
      produtoId: product.id,
      produto: product.nome,
      categoria: product.categoria,
      quantidade: quantity,
      precoUnitario: Number(product.preco),
      descontoUnitario: discount,
      subtotal: Math.round((Number(product.preco) - discount) * quantity * 100) / 100
    };
  });
}

function updateOrderTotal() {
  const deliveryFee = Number(saleForm.elements.taxaEntrega.value) || 0;
  let itemsTotalCents = 0;
  document.querySelectorAll(".sale-item-row").forEach((row) => {
    const product = cachedProducts.find((item) => String(item.id) === row.querySelector(".product-select").value);
    const quantity = Number(row.querySelector(".product-quantity").value) || 0;
    const discount = Number(row.querySelector(".product-discount").value) || 0;
    const unitPrice = product ? Number(product.preco) : 0;
    row.querySelector(".item-price").textContent = product ? money.format(unitPrice) : "R$ 0,00";
    if (product && discount <= unitPrice) {
      itemsTotalCents += Math.round((unitPrice - discount) * quantity * 100);
    }
  });
  const totalCents = itemsTotalCents + Math.round(deliveryFee * 100);
  document.querySelector("#order-total").textContent = money.format(totalCents / 100);
}

async function createSale(values) {
  if (!isStandalone) {
    const requestBody = {
      cliente: values.cliente,
      itens: values.itens.map(({ produtoId, quantidade, descontoUnitario }) => ({ produtoId, quantidade, descontoUnitario })),
      taxaEntrega: values.taxaEntrega,
      formaPagamento: values.formaPagamento,
      dataVenda: values.dataVenda
    };
    return request("/api/vendas", { method: "POST", body: JSON.stringify(requestBody) });
  }
  const now = localDateTimeValue(values.dataVenda);
  const total = Math.round((values.itens.reduce((sum, item) => sum + item.subtotal, 0) + values.taxaEntrega) * 100) / 100;
  if (total <= 0) throw new Error("O total da venda deve ser maior que zero.");
  const marmitas = values.itens.filter((item) => item.categoria === "MARMITA");
  const sale = {
    id: `${Date.now()}-${Math.random().toString(36).slice(2)}`,
    cliente: values.cliente,
    quantidade: marmitas.reduce((sum, item) => sum + item.quantidade, 0),
    valorUnitario: marmitas[0]?.precoUnitario || 0,
    taxaEntrega: values.taxaEntrega,
    formaPagamento: values.formaPagamento,
    itens: values.itens,
    valorTotal: total,
    realizadaEm: now,
    pagamentos: values.formaPagamento === "A_PRAZO" ? [] : [{
      id: `${Date.now()}-pagamento`, valor: total, formaPagamento: values.formaPagamento, realizadoEm: now
    }]
  };
  addLocalClient(values.cliente);
  saveLocal(storageKeys.sales, [sale, ...readLocal(storageKeys.sales)]);
  return sale;
}

async function deleteSale(saleId) {
  if (!isStandalone) return request(`/api/vendas/${saleId}`, { method: "DELETE" });
  saveLocal(storageKeys.sales, readLocal(storageKeys.sales).filter((sale) => sale.id !== saleId));
}

async function registerPayment(saleId, value, formaPagamento, dataPagamento) {
  if (!isStandalone) return request(`/api/vendas/${saleId}/pagamentos`, {
    method: "POST", body: JSON.stringify({ valor: value, formaPagamento, dataPagamento })
  });
  const sales = readLocal(storageKeys.sales);
  const sale = sales.find((item) => item.id === saleId);
  if (!sale) throw new Error("Venda não encontrada.");
  const valueCents = Math.round(value * 100);
  if (dataPagamento < saleDate(sale)) throw new Error("A data do pagamento não pode ser anterior à data da venda.");
  if (valueCents > currentBalanceCents(sale)) throw new Error("O recebimento não pode ser maior que o saldo devedor.");
  sale.pagamentos.push({ id: `${Date.now()}-pagamento`, valor: valueCents / 100, formaPagamento, realizadoEm: localDateTimeValue(dataPagamento) });
  saveLocal(storageKeys.sales, sales);
}

async function createExpense(values) {
  const valor = Number(values.valor);
  if (!values.descricao) throw new Error("Informe a descrição da saída.");
  if (!Number.isFinite(valor) || Math.round(valor * 100) <= 0) throw new Error("O valor da saída deve ser maior que zero.");
  if (!values.data) throw new Error("Informe a data da saída.");
  const body = {
    descricao: values.descricao,
    categoria: values.categoria,
    valor: Math.round(valor * 100) / 100,
    formaPagamento: values.formaPagamento || null,
    data: values.data
  };
  if (!isStandalone) return request("/api/despesas", { method: "POST", body: JSON.stringify(body) });
  const expense = { id: `${Date.now()}-${Math.random().toString(36).slice(2)}`, ...body };
  saveLocal(storageKeys.expenses, [expense, ...readLocal(storageKeys.expenses)]);
  return expense;
}

async function deleteExpense(expenseId) {
  if (!isStandalone) return request(`/api/despesas/${expenseId}`, { method: "DELETE" });
  saveLocal(storageKeys.expenses, readLocal(storageKeys.expenses).filter((expense) => expense.id !== expenseId));
}

function showExpenseDialog() {
  expenseForm.reset();
  expenseForm.elements.data.value = document.querySelector("#dashboard-date").value || localDateValue();
  document.querySelector("#expense-message").textContent = "";
  expenseDialog.showModal();
  expenseForm.elements.descricao.focus();
}

function showSaleDialog() {
  saleForm.reset();
  saleForm.elements.dataVenda.value = localDateValue();
  saleForm.elements.taxaEntrega.value = "0";
  document.querySelector("#sale-items").replaceChildren();
  addSaleItemRow();
  document.querySelector("#form-message").textContent = "";
  updateOrderTotal();
  saleDialog.showModal();
  saleForm.elements.cliente.focus();
}

function setActiveView(view) {
  document.querySelectorAll(".app-view").forEach((section) => {
    const active = section.id === `${view}-view`;
    section.hidden = !active;
    section.classList.toggle("is-active", active);
  });
  document.querySelectorAll(".nav-link[data-view]").forEach((button) => {
    const active = button.dataset.view === view;
    button.classList.toggle("is-active", active);
    if (active) button.setAttribute("aria-current", "page");
    else button.removeAttribute("aria-current");
  });
}

saleForm.addEventListener("input", updateOrderTotal);
document.querySelector("#add-sale-item").addEventListener("click", addSaleItemRow);
document.querySelector("#open-sale-dialog").addEventListener("click", showSaleDialog);
document.querySelector("#close-sale-dialog").addEventListener("click", () => saleDialog.close());
saleForm.addEventListener("submit", async (event) => {
  event.preventDefault();
  const message = document.querySelector("#form-message");
  message.textContent = "";
  const values = Object.fromEntries(new FormData(saleForm));
  values.cliente = values.cliente.trim();
  values.taxaEntrega = Number(values.taxaEntrega || 0);
  try {
    values.itens = getSaleItems();
    await createSale(values);
    document.querySelector("#dashboard-date").value = values.dataVenda;
    document.querySelector("#report-date").value = values.dataVenda;
    reportPeriod = "day";
    document.querySelectorAll(".period-button").forEach((button) => {
      const active = button.dataset.period === reportPeriod;
      button.classList.toggle("is-active", active);
      button.setAttribute("aria-pressed", String(active));
    });
    saleDialog.close();
    setActiveView("dashboard");
    await refreshData();
  } catch (error) {
    message.textContent = error.message;
  }
});

document.querySelector("#sales-list").addEventListener("click", async (event) => {
  const button = event.target.closest(".delete-sale");
  if (!button) return;
  if (!window.confirm("Excluir esta compra? O valor será removido dos relatórios e do caixa.")) return;
  try {
    await deleteSale(button.dataset.id);
    await refreshData();
  } catch (error) {
    window.alert(error.message);
  }
});

document.querySelector("#open-expense-dialog").addEventListener("click", showExpenseDialog);
document.querySelector("#close-expense-dialog").addEventListener("click", () => expenseDialog.close());
expenseForm.addEventListener("submit", async (event) => {
  event.preventDefault();
  const message = document.querySelector("#expense-message");
  message.textContent = "";
  const values = Object.fromEntries(new FormData(expenseForm));
  values.descricao = (values.descricao || "").trim();
  try {
    await createExpense(values);
    expenseDialog.close();
    // Mostra o caixa do dia da saída, onde ela é descontada do saldo.
    document.querySelector("#dashboard-date").value = values.data;
    setActiveView("dashboard");
    await refreshData();
  } catch (error) {
    message.textContent = error.message;
  }
});

document.querySelector("#daily-expenses-list").addEventListener("click", async (event) => {
  const button = event.target.closest(".delete-expense");
  if (!button) return;
  if (!window.confirm("Excluir esta saída? O valor deixará de ser descontado do caixa.")) return;
  try {
    await deleteExpense(button.dataset.id);
    await refreshData();
  } catch (error) {
    window.alert(error.message);
  }
});

document.querySelectorAll(".nav-link[data-view]").forEach((button) => {
  button.addEventListener("click", () => setActiveView(button.dataset.view));
});
document.querySelector("#dashboard-date").addEventListener("change", renderDashboard);
document.querySelector("#report-date").addEventListener("change", renderReport);
document.querySelector("#report-month").addEventListener("change", renderReport);
document.querySelector("#report-method").addEventListener("change", renderReport);
document.querySelector("#report-status").addEventListener("change", renderReport);
document.querySelectorAll(".period-button").forEach((button) => {
  button.addEventListener("click", () => {
    const previousPeriod = reportPeriod;
    reportPeriod = button.dataset.period;
    const monthly = reportPeriod === "month";
    document.querySelector("#report-day-picker").hidden = monthly;
    document.querySelector("#report-month-picker").hidden = !monthly;
    if (monthly && previousPeriod !== "month") {
      document.querySelector("#report-month").value = document.querySelector("#report-date").value.slice(0, 7);
    } else if (!monthly && previousPeriod === "month") {
      document.querySelector("#report-date").value = `${document.querySelector("#report-month").value}-01`;
    }
    document.querySelectorAll(".period-button").forEach((item) => {
      const active = item === button;
      item.classList.toggle("is-active", active);
      item.setAttribute("aria-pressed", String(active));
    });
    renderReport();
  });
});
document.querySelector("#client-search").addEventListener("input", renderClients);

document.querySelector("#debt-list").addEventListener("click", (event) => {
  const button = event.target.closest(".receive-button");
  if (!button) return;
  paymentForm.elements.vendaId.value = button.dataset.id;
  paymentForm.elements.valor.max = button.dataset.balance;
  paymentForm.elements.valor.value = button.dataset.balance;
  const today = localDateValue();
  paymentForm.elements.dataPagamento.min = button.dataset.saleDate || "";
  paymentForm.elements.dataPagamento.value = button.dataset.saleDate && button.dataset.saleDate > today ? button.dataset.saleDate : today;
  document.querySelector("#payment-title").textContent = button.dataset.name;
  document.querySelector("#payment-balance").textContent = money.format(button.dataset.balance);
  document.querySelector("#payment-message").textContent = "";
  paymentDialog.showModal();
});

document.querySelector("#close-payment-dialog").addEventListener("click", () => paymentDialog.close());
paymentForm.addEventListener("submit", async (event) => {
  event.preventDefault();
  const message = document.querySelector("#payment-message");
  message.textContent = "";
  try {
    const paidOn = paymentForm.elements.dataPagamento.value;
    if (!paidOn) throw new Error("Informe a data do pagamento.");
    await registerPayment(paymentForm.elements.vendaId.value, Number(paymentForm.elements.valor.value), paymentForm.elements.formaPagamento.value, paidOn);
    paymentDialog.close();
    // Mostra o caixa do dia em que o pagamento foi efetivado, onde o valor passa a ser contabilizado.
    document.querySelector("#dashboard-date").value = paidOn;
    setActiveView("dashboard");
    await refreshData();
  } catch (error) {
    message.textContent = error.message;
  }
});

function showLoadError(error) {
  document.querySelector("#dashboard-caption").textContent = `Não foi possível carregar os dados: ${error.message}`;
}

const today = localDateValue();
document.querySelector("#dashboard-date").value = today;
document.querySelector("#report-date").value = today;
document.querySelector("#report-month").value = today.slice(0, 7);
document.querySelector("#today-label").textContent = new Intl.DateTimeFormat("pt-BR", { dateStyle: "full" }).format(new Date());
refreshData().catch(showLoadError);