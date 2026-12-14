package com.queteli.ChefFinancas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.queteli.ChefFinancas.model.CategoriaDespesa;
import com.queteli.ChefFinancas.model.Despesa;
import com.queteli.ChefFinancas.model.FormaPagamento;
import com.queteli.ChefFinancas.model.Venda;
import com.queteli.ChefFinancas.service.DespesaService;
import com.queteli.ChefFinancas.service.GestaoFinanceiraService;
import com.queteli.ChefFinancas.service.GestaoFinanceiraService.ItemSolicitado;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@SpringBootTest
class RegimeDeCaixaTests {
	@Autowired
	private GestaoFinanceiraService financeiro;
	@Autowired
	private DespesaService despesas;

	private static BigDecimal reais(String valor) {
		return new BigDecimal(valor);
	}

	private Long primeiroProduto() {
		return financeiro.listarProdutos().get(0).id();
	}

	private BigDecimal recebidoEm(LocalDate data) {
		return financeiro.obterResumo(data).totalRecebido();
	}

	@Test
	void vendaNaNotaSoEntraNoCaixaDoDiaDoPagamento() {
		LocalDate diaVenda = LocalDate.of(2020, 3, 2);
		LocalDate diaPagamento = LocalDate.of(2020, 3, 5);
		Venda venda = financeiro.registrarVenda("Cliente Nota", List.of(new ItemSolicitado(primeiroProduto(), 2, null)),
				BigDecimal.ZERO, FormaPagamento.A_PRAZO, diaVenda);

		assertEquals(0, recebidoEm(diaVenda).signum(), "Venda na nota não pode entrar no caixa do dia da venda");

		financeiro.registrarRecebimento(venda.getId(), reais("10.00"), FormaPagamento.PIX, diaPagamento);
		financeiro.registrarRecebimento(venda.getId(), venda.getValorTotal().subtract(reais("10.00")),
				FormaPagamento.DINHEIRO, diaPagamento.plusDays(1));

		assertEquals(0, recebidoEm(diaVenda).signum());
		assertEquals(0, reais("10.00").compareTo(recebidoEm(diaPagamento)));
		assertEquals(0, reais("10.00").compareTo(financeiro.obterResumo(diaPagamento).porFormaPagamento().get(FormaPagamento.PIX)));
		assertEquals(0, venda.getValorTotal().subtract(reais("10.00")).compareTo(recebidoEm(diaPagamento.plusDays(1))));
	}

	@Test
	void vendaNaNotaPagaNoMesmoDiaEntraNoCaixaDoDia() {
		LocalDate dia = LocalDate.of(2020, 4, 10);
		Venda venda = financeiro.registrarVenda("Cliente Mesmo Dia", List.of(new ItemSolicitado(primeiroProduto(), 1, null)),
				BigDecimal.ZERO, FormaPagamento.A_PRAZO, dia);
		financeiro.registrarRecebimento(venda.getId(), venda.getValorTotal(), FormaPagamento.CARTAO, dia);
		assertEquals(0, venda.getValorTotal().compareTo(recebidoEm(dia)));
	}

	@Test
	void vendaPagaNoAtoEntraNoCaixaDoDiaDaVenda() {
		LocalDate dia = LocalDate.of(2020, 5, 20);
		Venda venda = financeiro.registrarVenda("Cliente À Vista", List.of(new ItemSolicitado(primeiroProduto(), 1, null)),
				BigDecimal.ZERO, FormaPagamento.DINHEIRO, dia);
		assertEquals(0, venda.getValorTotal().compareTo(recebidoEm(dia)));
	}

	@Test
	void saidasSaoSubtraidasDoSaldoDoDia() {
		LocalDate dia = LocalDate.of(2020, 7, 8);
		Venda venda = financeiro.registrarVenda("Cliente Saldo", List.of(new ItemSolicitado(primeiroProduto(), 3, null)),
				BigDecimal.ZERO, FormaPagamento.PIX, dia);
		despesas.registrar("Compra de ingredientes", CategoriaDespesa.INGREDIENTES, reais("12.50"), FormaPagamento.DINHEIRO, dia);
		despesas.registrar("Gasolina das entregas", CategoriaDespesa.COMBUSTIVEL, reais("7.50"), null, dia);
		despesas.registrar("Embalagens (outro dia)", CategoriaDespesa.EMBALAGENS, reais("99"), FormaPagamento.PIX, dia.plusDays(1));

		GestaoFinanceiraService.ResumoDiario resumo = financeiro.obterResumo(dia);
		assertEquals(0, venda.getValorTotal().compareTo(resumo.totalEntradas()));
		assertEquals(0, reais("20.00").compareTo(resumo.totalSaidas()));
		assertEquals(0, reais("12.50").compareTo(resumo.saidasPorFormaPagamento().get(FormaPagamento.DINHEIRO)));
		assertEquals(0, reais("7.50").compareTo(resumo.saidasSemFormaInformada()));
		assertEquals(0, venda.getValorTotal().subtract(reais("20.00")).compareTo(resumo.saldoDoDia()));
	}

	@Test
	void saidaPodeDeixarSaldoNegativoEPodeSerExcluida() {
		LocalDate dia = LocalDate.of(2020, 8, 3);
		Despesa despesa = despesas.registrar("Botijão de gás", CategoriaDespesa.CONTAS, reais("110"), FormaPagamento.PIX, dia);
		assertEquals(0, reais("-110.00").compareTo(financeiro.obterResumo(dia).saldoDoDia()));
		assertEquals(1, despesas.listar(dia, dia).size());
		despesas.excluir(despesa.id());
		assertEquals(0, financeiro.obterResumo(dia).saldoDoDia().signum());
		assertThrows(DespesaService.DespesaNaoEncontradaException.class, () -> despesas.excluir(despesa.id()));
	}

	@Test
	void saidaInvalidaEhRecusada() {
		LocalDate dia = LocalDate.of(2020, 8, 4);
		assertThrows(IllegalArgumentException.class, () -> despesas.registrar(" ", CategoriaDespesa.OUTROS, reais("1"), null, dia));
		assertThrows(IllegalArgumentException.class, () -> despesas.registrar("X", null, reais("1"), null, dia));
		assertThrows(IllegalArgumentException.class, () -> despesas.registrar("X", CategoriaDespesa.OUTROS, reais("0"), null, dia));
		assertThrows(IllegalArgumentException.class, () -> despesas.registrar("X", CategoriaDespesa.OUTROS, reais("1"), FormaPagamento.A_PRAZO, dia));
	}

	@Test
	void pagamentoNaoPodeSerAnteriorAVenda() {
		LocalDate diaVenda = LocalDate.of(2020, 6, 15);
		Venda venda = financeiro.registrarVenda("Cliente Data", List.of(new ItemSolicitado(primeiroProduto(), 1, null)),
				BigDecimal.ZERO, FormaPagamento.A_PRAZO, diaVenda);
		assertThrows(IllegalArgumentException.class, () -> financeiro.registrarRecebimento(venda.getId(),
				venda.getValorTotal(), FormaPagamento.PIX, diaVenda.minusDays(1)));
	}
}
