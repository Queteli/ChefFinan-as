package com.queteli.ChefFinancas.service;

import com.queteli.ChefFinancas.model.CategoriaDespesa;
import com.queteli.ChefFinancas.model.Despesa;
import com.queteli.ChefFinancas.model.FormaPagamento;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class DespesaService {
	private static final RowMapper<Despesa> MAPEAR_DESPESA = (rs, row) -> {
		String forma = rs.getString("forma_pagamento");
		return new Despesa(UUID.fromString(rs.getString("id")), rs.getString("descricao"),
				CategoriaDespesa.valueOf(rs.getString("categoria")), rs.getBigDecimal("valor"),
				forma == null ? null : FormaPagamento.valueOf(forma), rs.getDate("data_despesa").toLocalDate());
	};

	private final JdbcTemplate jdbc;

	public DespesaService(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	@Transactional
	public Despesa registrar(String descricao, CategoriaDespesa categoria, BigDecimal valor,
			FormaPagamento formaPagamento, LocalDate data) {
		if (descricao == null || descricao.isBlank()) {
			throw new IllegalArgumentException("Informe a descrição da saída.");
		}
		if (descricao.trim().length() > 180) {
			throw new IllegalArgumentException("A descrição deve ter no máximo 180 caracteres.");
		}
		if (categoria == null) {
			throw new IllegalArgumentException("Selecione a categoria da saída.");
		}
		if (valor == null || valor.setScale(2, RoundingMode.HALF_UP).signum() <= 0) {
			throw new IllegalArgumentException("O valor da saída deve ser maior que zero.");
		}
		if (formaPagamento == FormaPagamento.A_PRAZO) {
			throw new IllegalArgumentException("Registre a saída no dia em que ela for paga, em dinheiro, Pix ou cartão.");
		}
		BigDecimal valorArredondado = valor.setScale(2, RoundingMode.HALF_UP);
		LocalDate dataSaida = data == null ? LocalDate.now() : data;
		UUID id = UUID.randomUUID();
		jdbc.update("INSERT INTO despesas (id, descricao, categoria, valor, forma_pagamento, data_despesa) VALUES (?, ?, ?, ?, ?, ?)",
				id.toString(), descricao.trim(), categoria.name(), valorArredondado,
				formaPagamento == null ? null : formaPagamento.name(), Date.valueOf(dataSaida));
		return new Despesa(id, descricao.trim(), categoria, valorArredondado, formaPagamento, dataSaida);
	}

	@Transactional
	public void excluir(UUID id) {
		if (jdbc.update("DELETE FROM despesas WHERE id = ?", id.toString()) == 0) {
			throw new DespesaNaoEncontradaException("Saída não encontrada.");
		}
	}

	@Transactional(readOnly = true)
	public List<Despesa> listar(LocalDate inicio, LocalDate fim) {
		String sql = "SELECT id, descricao, categoria, valor, forma_pagamento, data_despesa FROM despesas";
		String ordem = " ORDER BY data_despesa DESC, criado_em DESC";
		if (inicio == null && fim == null) {
			return jdbc.query(sql + ordem, MAPEAR_DESPESA);
		}
		LocalDate de = inicio == null ? LocalDate.of(1900, 1, 1) : inicio;
		LocalDate ate = fim == null ? LocalDate.of(9999, 12, 31) : fim;
		if (ate.isBefore(de)) {
			throw new IllegalArgumentException("A data final não pode ser anterior à data inicial.");
		}
		return jdbc.query(sql + " WHERE data_despesa BETWEEN ? AND ?" + ordem, MAPEAR_DESPESA,
				Date.valueOf(de), Date.valueOf(ate));
	}

	/** Total de saídas do dia, separado pela forma de pagamento (null = não informada). */
	@Transactional(readOnly = true)
	public TotaisSaidas totaisDoDia(LocalDate data) {
		Map<FormaPagamento, BigDecimal> porForma = new EnumMap<>(FormaPagamento.class);
		for (FormaPagamento forma : FormaPagamento.values()) {
			if (forma != FormaPagamento.A_PRAZO) porForma.put(forma, BigDecimal.ZERO);
		}
		BigDecimal[] semForma = { BigDecimal.ZERO };
		RowCallbackHandler somar = rs -> {
			String forma = rs.getString("forma_pagamento");
			if (forma == null) semForma[0] = rs.getBigDecimal("total");
			else porForma.put(FormaPagamento.valueOf(forma), rs.getBigDecimal("total"));
		};
		jdbc.query("SELECT forma_pagamento, SUM(valor) AS total FROM despesas WHERE data_despesa = ? GROUP BY forma_pagamento",
				somar, Date.valueOf(data));
		BigDecimal total = porForma.values().stream().reduce(semForma[0], BigDecimal::add);
		return new TotaisSaidas(porForma, semForma[0], total);
	}

	public record TotaisSaidas(Map<FormaPagamento, BigDecimal> porFormaPagamento, BigDecimal semFormaInformada,
			BigDecimal total) {
	}

	public static class DespesaNaoEncontradaException extends RuntimeException {
		public DespesaNaoEncontradaException(String mensagem) {
			super(mensagem);
		}
	}
}
