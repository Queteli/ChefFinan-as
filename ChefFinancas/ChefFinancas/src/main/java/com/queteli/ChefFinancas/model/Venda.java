package com.queteli.ChefFinancas.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public class Venda {
	private final UUID id;
	private final String cliente;
	private final int quantidade;
	private final BigDecimal valorUnitario;
	private final BigDecimal taxaEntrega;
	private final BigDecimal valorTotal;
	private final FormaPagamento formaPagamento;
	private final LocalDateTime realizadaEm;
	private final List<ItemVenda> itens;
	private final List<Pagamento> pagamentos;

	public Venda(UUID id, String cliente, int quantidade, BigDecimal valorUnitario, BigDecimal taxaEntrega,
			BigDecimal valorTotal, FormaPagamento formaPagamento, LocalDateTime realizadaEm,
			List<ItemVenda> itens, List<Pagamento> pagamentos) {
		this.id = id;
		this.cliente = cliente;
		this.quantidade = quantidade;
		this.valorUnitario = valorUnitario;
		this.taxaEntrega = taxaEntrega;
		this.valorTotal = valorTotal;
		this.formaPagamento = formaPagamento;
		this.realizadaEm = realizadaEm;
		this.itens = List.copyOf(itens);
		this.pagamentos = List.copyOf(pagamentos);
	}

	public BigDecimal getValorPago() {
		return pagamentos.stream().map(Pagamento::getValor).reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	public BigDecimal getSaldoDevedor() {
		return valorTotal.subtract(getValorPago()).max(BigDecimal.ZERO);
	}

	public String getStatusPagamento() {
		if (getSaldoDevedor().signum() == 0) return "PAGO";
		return getValorPago().signum() > 0 ? "PARCIAL" : "EM_ABERTO";
	}

	public UUID getId() {
		return id;
	}

	public String getCliente() {
		return cliente;
	}

	public int getQuantidade() {
		return quantidade;
	}

	public BigDecimal getValorUnitario() {
		return valorUnitario;
	}

	public BigDecimal getTaxaEntrega() {
		return taxaEntrega;
	}

	public BigDecimal getValorTotal() {
		return valorTotal;
	}

	public FormaPagamento getFormaPagamento() {
		return formaPagamento;
	}

	public LocalDateTime getRealizadaEm() {
		return realizadaEm;
	}

	public List<ItemVenda> getItens() {
		return itens;
	}

	public List<Pagamento> getPagamentos() {
		return pagamentos;
	}
}