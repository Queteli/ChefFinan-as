package com.queteli.ChefFinancas.service;

import com.queteli.ChefFinancas.model.FormaPagamento;
import com.queteli.ChefFinancas.model.ItemVenda;
import com.queteli.ChefFinancas.model.Pagamento;
import com.queteli.ChefFinancas.model.Produto;
import com.queteli.ChefFinancas.model.Venda;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class GestaoFinanceiraService {
	private final JdbcTemplate jdbc;
	private final DespesaService despesas;

	public GestaoFinanceiraService(JdbcTemplate jdbc, DespesaService despesas) {
		this.jdbc = jdbc;
		this.despesas = despesas;
	}

	@Transactional
	public Venda registrarVenda(String cliente, List<ItemSolicitado> itensSolicitados,
			BigDecimal taxaEntrega, FormaPagamento formaPagamento, LocalDate dataVenda) {
		if (cliente == null || cliente.isBlank()) {
			throw new IllegalArgumentException("Informe o nome do cliente.");
		}
		validarValor(taxaEntrega == null ? BigDecimal.ZERO : taxaEntrega,
				"A taxa de entrega não pode ser negativa.", true);
		if (formaPagamento == null) {
			throw new IllegalArgumentException("Selecione uma forma de pagamento.");
		}
		if (itensSolicitados == null || itensSolicitados.isEmpty()) {
			throw new IllegalArgumentException("Adicione ao menos um produto à venda.");
		}

		List<ItemVenda> itens = new ArrayList<>();
		taxaEntrega = taxaEntrega == null ? BigDecimal.ZERO : taxaEntrega.setScale(2, RoundingMode.HALF_UP);
		BigDecimal total = taxaEntrega;
		int quantidadeMarmitas = 0;
		BigDecimal precoMarmita = BigDecimal.ZERO;
		for (ItemSolicitado solicitado : itensSolicitados) {
			if (solicitado.produtoId() == null || solicitado.quantidade() < 1) {
				throw new IllegalArgumentException("Selecione um produto e informe uma quantidade válida.");
			}
			Produto produto = buscarProduto(solicitado.produtoId());
			BigDecimal desconto = solicitado.descontoUnitario() == null
					? BigDecimal.ZERO : solicitado.descontoUnitario().setScale(2, RoundingMode.HALF_UP);
			validarValor(desconto, "O desconto não pode ser negativo.", true);
			if (desconto.compareTo(produto.preco()) > 0) {
				throw new IllegalArgumentException("O desconto não pode ultrapassar o preço do produto.");
			}
			BigDecimal subtotal = produto.preco().subtract(desconto)
					.multiply(BigDecimal.valueOf(solicitado.quantidade())).setScale(2, RoundingMode.HALF_UP);
			itens.add(new ItemVenda(produto.id(), produto.nome(), produto.categoria(), solicitado.quantidade(),
					produto.preco(), desconto, subtotal));
			total = total.add(subtotal);
			if ("MARMITA".equals(produto.categoria())) {
				quantidadeMarmitas += solicitado.quantidade();
				precoMarmita = produto.preco();
			}
		}
		total = total.setScale(2, RoundingMode.HALF_UP);
		if (total.signum() <= 0) {
			throw new IllegalArgumentException("O total da venda deve ser maior que zero.");
		}

		LocalDateTime realizadaEm = LocalDateTime.of(
				dataVenda == null ? LocalDate.now() : dataVenda, LocalTime.now());
		long clienteId = buscarOuCriarCliente(cliente.trim());
		String vendaId = UUID.randomUUID().toString();
		// Vendas "na nota" (A_PRAZO) não geram pagamento: o valor só entra no caixa quando for recebido.
		boolean pagaNoAto = formaPagamento != FormaPagamento.A_PRAZO;
		jdbc.update("INSERT INTO vendas (id, cliente_id, forma_pagamento, data_venda, taxa_entrega, valor_total, status_pagamento) VALUES (?, ?, ?, ?, ?, ?, ?)",
				vendaId, clienteId, formaPagamento.name(), Timestamp.valueOf(realizadaEm),
				taxaEntrega, total, pagaNoAto ? "PAGO" : "EM_ABERTO");
		for (ItemVenda item : itens) {
			jdbc.update("INSERT INTO itens_venda (venda_id, produto_id, nome_produto, categoria, quantidade, preco_unitario, desconto_unitario, subtotal) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
					vendaId, item.produtoId(), item.produto(), item.categoria(), item.quantidade(),
					item.precoUnitario(), item.descontoUnitario(), item.subtotal());
		}
		if (pagaNoAto) {
			inserirPagamento(vendaId, total, formaPagamento, realizadaEm);
		}
		return buscarVenda(UUID.fromString(vendaId));
	}

	@Transactional
	public void excluirVenda(UUID vendaId) {
		if (jdbc.update("DELETE FROM vendas WHERE id = ?", vendaId.toString()) == 0) {
			throw new VendaNaoEncontradaException("Venda não encontrada.");
		}
	}

	@Transactional
	public Pagamento registrarRecebimento(UUID vendaId, BigDecimal valor, FormaPagamento formaPagamento,
			LocalDate dataPagamento) {
		validarValor(valor, "O valor recebido deve ser maior que zero.", false);
		valor = valor.setScale(2, RoundingMode.HALF_UP);
		validarValor(valor, "O valor recebido deve ser maior que zero.", false);
		if (formaPagamento == null || formaPagamento == FormaPagamento.A_PRAZO) {
			throw new IllegalArgumentException("Escolha dinheiro, Pix ou cartão para registrar o recebimento.");
		}
		Venda venda = buscarVenda(vendaId);
		if (valor.compareTo(venda.getSaldoDevedor()) > 0) {
			throw new IllegalArgumentException("O valor recebido não pode ultrapassar o saldo em aberto.");
		}
		LocalDate diaPagamento = dataPagamento == null ? LocalDate.now() : dataPagamento;
		if (diaPagamento.isBefore(venda.getRealizadaEm().toLocalDate())) {
			throw new IllegalArgumentException("A data do pagamento não pode ser anterior à data da venda.");
		}
		LocalDateTime realizadoEm = LocalDateTime.of(diaPagamento, LocalTime.now());
		String pagamentoId = inserirPagamento(vendaId.toString(), valor, formaPagamento, realizadoEm);
		BigDecimal totalPago = venda.getValorPago().add(valor);
		String status = totalPago.compareTo(venda.getValorTotal()) >= 0 ? "PAGO" : "PARCIAL";
		jdbc.update("UPDATE vendas SET status_pagamento = ? WHERE id = ?", status, vendaId.toString());
		return new Pagamento(UUID.fromString(pagamentoId), valor, formaPagamento, realizadoEm);
	}

	@Transactional(readOnly = true)
	public List<Venda> listarVendas() {
		List<String> ids = jdbc.queryForList("SELECT id FROM vendas ORDER BY data_venda DESC", String.class);
		return ids.stream().map(UUID::fromString).map(this::buscarVenda).toList();
	}

	@Transactional(readOnly = true)
	public List<String> listarClientes() {
		return jdbc.queryForList("SELECT nome FROM clientes ORDER BY LOWER(nome)", String.class);
	}

	@Transactional(readOnly = true)
	public List<Produto> listarProdutos() {
		return jdbc.query("SELECT id, nome, categoria, preco FROM produtos WHERE ativo = TRUE ORDER BY categoria, nome",
				(rs, row) -> new Produto(rs.getLong("id"), rs.getString("nome"),
						rs.getString("categoria"), rs.getBigDecimal("preco")));
	}

	@Transactional(readOnly = true)
	public List<Venda> listarPendencias() {
		return listarVendas().stream().filter(venda -> venda.getSaldoDevedor().signum() > 0).toList();
	}

	@Transactional(readOnly = true)
	public ResumoDiario obterResumo(LocalDate data) {
		Map<FormaPagamento, BigDecimal> totais = new EnumMap<>(FormaPagamento.class);
		for (FormaPagamento forma : FormaPagamento.values()) {
			totais.put(forma, BigDecimal.ZERO);
		}
		// Regime de caixa: só entra no caixa do dia o que foi efetivamente recebido nesta data,
		// independentemente da data da venda (vendas "na nota" entram no dia em que forem pagas).
		RowCallbackHandler somarPorForma = rs -> totais.put(FormaPagamento.valueOf(rs.getString("forma_pagamento")),
				rs.getBigDecimal("total"));
		jdbc.query("SELECT forma_pagamento, SUM(valor) AS total FROM pagamentos WHERE realizado_em >= ? AND realizado_em < ? GROUP BY forma_pagamento",
				somarPorForma, Timestamp.valueOf(data.atStartOfDay()), Timestamp.valueOf(data.plusDays(1).atStartOfDay()));
		BigDecimal totalRecebido = totais.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
		BigDecimal totalEmAberto = listarPendencias().stream()
				.map(Venda::getSaldoDevedor).reduce(BigDecimal.ZERO, BigDecimal::add);
		// Saídas (despesas) pagas no dia são subtraídas das entradas para chegar ao saldo líquido.
		DespesaService.TotaisSaidas saidas = despesas.totaisDoDia(data);
		BigDecimal saldoDoDia = totalRecebido.subtract(saidas.total());
		return new ResumoDiario(data, totais, totalRecebido, totalEmAberto, totalRecebido,
				saidas.porFormaPagamento(), saidas.semFormaInformada(), saidas.total(), saldoDoDia);
	}

	private String inserirPagamento(String vendaId, BigDecimal valor, FormaPagamento formaPagamento,
			LocalDateTime realizadoEm) {
		String id = UUID.randomUUID().toString();
		jdbc.update("INSERT INTO pagamentos (id, venda_id, valor, forma_pagamento, realizado_em) VALUES (?, ?, ?, ?, ?)",
				id, vendaId, valor, formaPagamento.name(), Timestamp.valueOf(realizadoEm));
		return id;
	}

	private long buscarOuCriarCliente(String nome) {
		List<Long> ids = jdbc.queryForList("SELECT id FROM clientes WHERE LOWER(nome) = LOWER(?)", Long.class, nome);
		if (!ids.isEmpty()) return ids.get(0);
		jdbc.update("INSERT INTO clientes (nome) VALUES (?)", nome);
		return jdbc.queryForObject("SELECT id FROM clientes WHERE LOWER(nome) = LOWER(?)", Long.class, nome);
	}

	private Produto buscarProduto(long produtoId) {
		try {
			return jdbc.queryForObject("SELECT id, nome, categoria, preco FROM produtos WHERE id = ? AND ativo = TRUE",
					(rs, row) -> new Produto(rs.getLong("id"), rs.getString("nome"),
							rs.getString("categoria"), rs.getBigDecimal("preco")), produtoId);
		} catch (EmptyResultDataAccessException exception) {
			throw new IllegalArgumentException("O produto selecionado não está disponível.");
		}
	}

	private Venda buscarVenda(UUID vendaId) {
		VendaBase base;
		try {
			base = jdbc.queryForObject("SELECT v.id, c.nome AS cliente, v.forma_pagamento, v.data_venda, v.taxa_entrega, v.valor_total FROM vendas v JOIN clientes c ON c.id = v.cliente_id WHERE v.id = ?",
					(rs, row) -> new VendaBase(rs.getString("id"), rs.getString("cliente"),
							FormaPagamento.valueOf(rs.getString("forma_pagamento")),
							rs.getTimestamp("data_venda").toLocalDateTime(), rs.getBigDecimal("taxa_entrega"),
							rs.getBigDecimal("valor_total")), vendaId.toString());
		} catch (EmptyResultDataAccessException exception) {
			throw new VendaNaoEncontradaException("Venda não encontrada.");
		}
		List<ItemVenda> itens = jdbc.query("SELECT produto_id, nome_produto, categoria, quantidade, preco_unitario, desconto_unitario, subtotal FROM itens_venda WHERE venda_id = ? ORDER BY id",
				(rs, row) -> new ItemVenda(rs.getLong("produto_id"), rs.getString("nome_produto"),
						rs.getString("categoria"), rs.getInt("quantidade"), rs.getBigDecimal("preco_unitario"),
						rs.getBigDecimal("desconto_unitario"), rs.getBigDecimal("subtotal")), vendaId.toString());
		List<Pagamento> pagamentos = jdbc.query("SELECT id, valor, forma_pagamento, realizado_em FROM pagamentos WHERE venda_id = ? ORDER BY realizado_em, id",
				(rs, row) -> new Pagamento(UUID.fromString(rs.getString("id")), rs.getBigDecimal("valor"),
						FormaPagamento.valueOf(rs.getString("forma_pagamento")),
						rs.getTimestamp("realizado_em").toLocalDateTime()), vendaId.toString());
		int quantidadeMarmitas = itens.stream().filter(item -> "MARMITA".equals(item.categoria()))
				.mapToInt(ItemVenda::quantidade).sum();
		BigDecimal precoUnitario = itens.stream().filter(item -> "MARMITA".equals(item.categoria()))
				.map(ItemVenda::precoUnitario).findFirst().orElse(BigDecimal.ZERO);
		return new Venda(vendaId, base.cliente(), quantidadeMarmitas, precoUnitario, base.taxaEntrega(),
				base.valorTotal(), base.formaPagamento(), base.realizadaEm(), itens, pagamentos);
	}

	private void validarValor(BigDecimal valor, String mensagem, boolean permiteZero) {
		if (valor == null || (permiteZero ? valor.signum() < 0 : valor.signum() <= 0)) {
			throw new IllegalArgumentException(mensagem);
		}
	}

	public record ResumoDiario(LocalDate data, Map<FormaPagamento, BigDecimal> porFormaPagamento,
			BigDecimal totalRecebido, BigDecimal totalEmAberto, BigDecimal totalEntradas,
			Map<FormaPagamento, BigDecimal> saidasPorFormaPagamento, BigDecimal saidasSemFormaInformada,
			BigDecimal totalSaidas, BigDecimal saldoDoDia) {
	}

	public record ItemSolicitado(Long produtoId, int quantidade, BigDecimal descontoUnitario) {
	}

	private record VendaBase(String id, String cliente, FormaPagamento formaPagamento,
			LocalDateTime realizadaEm, BigDecimal taxaEntrega, BigDecimal valorTotal) {
	}

	public static class VendaNaoEncontradaException extends RuntimeException {
		public VendaNaoEncontradaException(String mensagem) {
			super(mensagem);
		}
	}
}