package com.queteli.ChefFinancas.model;

import java.math.BigDecimal;

public record ItemVenda(Long produtoId, String produto, String categoria, int quantidade,
		BigDecimal precoUnitario, BigDecimal descontoUnitario, BigDecimal subtotal) {
}