package com.queteli.ChefFinancas.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public class Pagamento {
	private final UUID id;
	private final BigDecimal valor;
	private final FormaPagamento formaPagamento;
	private final LocalDateTime realizadoEm;

	public Pagamento(UUID id, BigDecimal valor, FormaPagamento formaPagamento, LocalDateTime realizadoEm) {
		this.id = id;
		this.valor = valor;
		this.formaPagamento = formaPagamento;
		this.realizadoEm = realizadoEm;
	}

	public UUID getId() {
		return id;
	}

	public BigDecimal getValor() {
		return valor;
	}

	public FormaPagamento getFormaPagamento() {
		return formaPagamento;
	}

	public LocalDateTime getRealizadoEm() {
		return realizadoEm;
	}
}