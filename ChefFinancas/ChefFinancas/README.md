# ChefFinanças

Sistema web de gestão financeira para quem vende marmitas. O projeto foi desenvolvido em Java com Spring Boot, usando orientação a objetos para representar vendas e pagamentos e separar as regras financeiras da interface.

## Funcionalidades

- Registro de cliente, quantidade, preço por marmita e taxa de entrega.
- Inclusão de valores adicionais de sobremesa e bebida no pedido.
- Registro de vendas somente com sobremesa ou bebida, sem exigir marmitas.
- Catálogo de marmitas, sobremesas e bebidas com preços automáticos e possibilidade de combinar itens.
- Desconto unitário por produto, aplicado ao subtotal antes do cálculo da venda.
- Registro do pagamento em dinheiro, Pix, cartão ou na nota.
- Exclusão de venda cancelada, com confirmação antes de remover.
- Resumo diário do total recebido, discriminado por forma de pagamento.
- Lista de vendas realizadas no dia selecionado.
- Acompanhamento das vendas na nota, com recebimentos parciais ou totais em dinheiro, Pix ou cartão.
- Registro da data efetiva de cada recebimento, contabilizado no dia e mês informados.
- Registro de saídas (despesas) com descrição, categoria (ingredientes, embalagens, combustível, contas, equipamentos, outros), valor, data e forma de pagamento opcional; exclusão com confirmação.
- Caixa do dia com total de entradas, total de saídas e saldo final (entradas − saídas), também por período nos relatórios.
- Caixa diário em regime de caixa: vendas na nota não entram no caixa do dia da venda; o valor é somado no caixa do dia em que o pagamento é recebido (ou no mesmo dia, se for pago no dia da venda).
- Identificação dos recebimentos originados de quitação de nota, com a data da compra original.
- Relatórios por dia, semana ou mês com escolha de mês e ano, total vendido, recebido e saldo em aberto.
- Lista de todas as vendas lançadas na nota no período, pagas ou pendentes, com data, cliente e valor original.
- Filtros de relatório por forma de pagamento (dinheiro, Pix, cartão ou na nota) e situação (pago, em aberto ou parcial).
- Navegação lateral e página de clientes com busca e sugestões automáticas no cadastro de vendas.
- Registro de vendas retroativas usando a data escolhida no formulário.
- Cálculo automático do total do pedido e do saldo devedor.

## Requisitos

- Java 17 ou superior.
- Maven Wrapper incluído no repositório.

## Como executar

No Windows, abra o terminal na pasta do projeto e execute:

```powershell
.\mvnw.cmd spring-boot:run
```

Depois, acesse http://localhost:8080.

Para executar os testes:

```powershell
.\mvnw.cmd test
```

## Persistência dos dados

Ao executar pelo Spring Boot, clientes, catálogo, vendas, itens, descontos e pagamentos são salvos no banco H2 em arquivo local (`cheffinancas-data.mv.db`) e permanecem após reiniciar a aplicação. O status e o saldo são calculados a partir dos pagamentos registrados, e o catálogo inicial é criado automaticamente.

O banco é aberto com `REUSE_SPACE=FALSE`, para que nenhuma venda, pagamento ou saída se perca se o sistema for fechado à força (terminal fechado pelo X, parada pela IDE, queda de energia). Como o arquivo cresce um pouco a cada gravação, ele é compactado automaticamente sempre que o sistema inicia (a compactação é ignorada se o banco já estiver aberto por outra instância).

Ao abrir `src/main/resources/static/index.html` diretamente, a interface usa o armazenamento local do navegador como modo de demonstração e não acessa o banco H2. Para usar a persistência, inicie o Spring Boot e acesse http://localhost:8080. O formulário permite combinar produtos do catálogo e aplicar desconto unitário.