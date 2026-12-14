package com.queteli.ChefFinancas.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Saída financeira do negócio (compra de ingredientes, gasolina, embalagens etc.).
 * É subtraída do caixa do dia em que foi paga.
 */
public record Despesa(UUID id, String descricao, CategoriaDespesa categoria, BigDecimal valor,
		FormaPagamento formaPagamento, LocalDate data) {
}
