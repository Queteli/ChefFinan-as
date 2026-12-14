package com.queteli.ChefFinancas.controller;

import com.queteli.ChefFinancas.model.CategoriaDespesa;
import com.queteli.ChefFinancas.model.Despesa;
import com.queteli.ChefFinancas.model.FormaPagamento;
import com.queteli.ChefFinancas.model.Pagamento;
import com.queteli.ChefFinancas.model.Produto;
import com.queteli.ChefFinancas.model.Venda;
import com.queteli.ChefFinancas.service.DespesaService;
import com.queteli.ChefFinancas.service.GestaoFinanceiraService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
public class FinanceiroController {
	private final GestaoFinanceiraService financeiro;
	private final DespesaService despesas;

	public FinanceiroController(GestaoFinanceiraService financeiro, DespesaService despesas) {
		this.financeiro = financeiro;
		this.despesas = despesas;
	}

	@GetMapping("/api/resumo")
	public GestaoFinanceiraService.ResumoDiario resumo(
			@RequestParam(required = false) LocalDate data) {
		return financeiro.obterResumo(data == null ? LocalDate.now() : data);
	}

	@GetMapping("/api/vendas")
	public List<Venda> vendas() {
		return financeiro.listarVendas();
	}

	@GetMapping("/api/clientes")
	public List<String> clientes() {
		return financeiro.listarClientes();
	}

	@GetMapping("/api/produtos")
	public List<Produto> produtos() {
		return financeiro.listarProdutos();
	}

	@PostMapping("/api/vendas")
	@ResponseStatus(HttpStatus.CREATED)
	public Venda registrarVenda(@RequestBody NovaVendaRequest request) {
		List<GestaoFinanceiraService.ItemSolicitado> itens = request.itens() == null ? List.of()
				: request.itens().stream().map(item -> new GestaoFinanceiraService.ItemSolicitado(
						item.produtoId(), item.quantidade(), item.descontoUnitario())).toList();
		return financeiro.registrarVenda(request.cliente(), itens,
				request.taxaEntrega() == null ? BigDecimal.ZERO : request.taxaEntrega(),
				request.formaPagamento(), request.dataVenda());
	}

	@DeleteMapping("/api/vendas/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void excluirVenda(@PathVariable UUID id) {
		financeiro.excluirVenda(id);
	}

	@GetMapping("/api/pendencias")
	public List<Venda> pendencias() {
		return financeiro.listarPendencias();
	}

	@PostMapping("/api/vendas/{id}/pagamentos")
	@ResponseStatus(HttpStatus.CREATED)
	public Pagamento registrarPagamento(@PathVariable UUID id, @RequestBody NovoPagamentoRequest request) {
		return financeiro.registrarRecebimento(id, request.valor(), request.formaPagamento(), request.dataPagamento());
	}

	@GetMapping("/api/despesas")
	public List<Despesa> listarDespesas(@RequestParam(required = false) LocalDate inicio,
			@RequestParam(required = false) LocalDate fim) {
		return despesas.listar(inicio, fim);
	}

	@PostMapping("/api/despesas")
	@ResponseStatus(HttpStatus.CREATED)
	public Despesa registrarDespesa(@RequestBody NovaDespesaRequest request) {
		return despesas.registrar(request.descricao(), request.categoria(), request.valor(),
				request.formaPagamento(), request.data());
	}

	@DeleteMapping("/api/despesas/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void excluirDespesa(@PathVariable UUID id) {
		despesas.excluir(id);
	}

	public record NovaDespesaRequest(String descricao, CategoriaDespesa categoria, BigDecimal valor,
			FormaPagamento formaPagamento, LocalDate data) {
	}

	public record NovaVendaRequest(String cliente, List<ItemRequest> itens, BigDecimal taxaEntrega,
			FormaPagamento formaPagamento, LocalDate dataVenda) {
	}

	public record ItemRequest(Long produtoId, int quantidade, BigDecimal descontoUnitario) {
	}

	public record NovoPagamentoRequest(BigDecimal valor, FormaPagamento formaPagamento, LocalDate dataPagamento) {
	}
}

@RestControllerAdvice
class FinanceiroExceptionHandler {
	@ExceptionHandler(IllegalArgumentException.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	public Map<String, String> tratarValidacao(IllegalArgumentException exception) {
		return Map.of("erro", exception.getMessage());
	}

	@ExceptionHandler(DespesaService.DespesaNaoEncontradaException.class)
	@ResponseStatus(HttpStatus.NOT_FOUND)
	public Map<String, String> tratarDespesaNaoEncontrada(RuntimeException exception) {
		return Map.of("erro", exception.getMessage());
	}

	@ExceptionHandler({ org.springframework.web.bind.MissingServletRequestParameterException.class,
			org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class })
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	public Map<String, String> tratarParametroInvalido(Exception exception) {
		return Map.of("erro", "Parâmetros inválidos. Confira o período e os filtros.");
	}

	@ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	public Map<String, String> tratarCorpoInvalido(Exception exception) {
		return Map.of("erro", "Dados inválidos. Confira os campos preenchidos.");
	}

	@ExceptionHandler(GestaoFinanceiraService.VendaNaoEncontradaException.class)
	@ResponseStatus(HttpStatus.NOT_FOUND)
	public Map<String, String> tratarNaoEncontrada(RuntimeException exception) {
		return Map.of("erro", exception.getMessage());
	}
}