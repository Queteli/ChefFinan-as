package com.queteli.ChefFinancas.model;

import java.math.BigDecimal;

public record Produto(Long id, String nome, String categoria, BigDecimal preco) {
}