INSERT INTO produtos (nome, categoria, preco)
SELECT 'Marmita padrão', 'MARMITA', 20.00
WHERE NOT EXISTS (SELECT 1 FROM produtos WHERE nome = 'Marmita padrão');

INSERT INTO produtos (nome, categoria, preco)
SELECT 'Marmita Feijoada', 'MARMITA', 25.00
WHERE NOT EXISTS (SELECT 1 FROM produtos WHERE nome = 'Marmita Feijoada');

INSERT INTO produtos (nome, categoria, preco)
SELECT 'Pudim', 'SOBREMESA', 15.00
WHERE NOT EXISTS (SELECT 1 FROM produtos WHERE nome = 'Pudim');

INSERT INTO produtos (nome, categoria, preco)
SELECT 'Bolo de pote', 'SOBREMESA', 15.00
WHERE NOT EXISTS (SELECT 1 FROM produtos WHERE nome = 'Bolo de pote');

INSERT INTO produtos (nome, categoria, preco)
SELECT 'Mousse de maracujá', 'SOBREMESA', 7.00
WHERE NOT EXISTS (SELECT 1 FROM produtos WHERE nome = 'Mousse de maracujá');

INSERT INTO produtos (nome, categoria, preco)
SELECT 'Refrigerante em lata', 'BEBIDA', 7.00
WHERE NOT EXISTS (SELECT 1 FROM produtos WHERE nome = 'Refrigerante em lata');

INSERT INTO produtos (nome, categoria, preco)
SELECT 'Refrigerante 1L', 'BEBIDA', 9.00
WHERE NOT EXISTS (SELECT 1 FROM produtos WHERE nome = 'Refrigerante 1L');

INSERT INTO produtos (nome, categoria, preco)
SELECT 'Refrigerante 2L', 'BEBIDA', 12.00
WHERE NOT EXISTS (SELECT 1 FROM produtos WHERE nome = 'Refrigerante 2L');

INSERT INTO produtos (nome, categoria, preco)
SELECT 'Coca-Cola 2L', 'BEBIDA', 15.00
WHERE NOT EXISTS (SELECT 1 FROM produtos WHERE nome = 'Coca-Cola 2L');

INSERT INTO produtos (nome, categoria, preco)
SELECT 'Suco de goiaba', 'BEBIDA', 7.00
WHERE NOT EXISTS (SELECT 1 FROM produtos WHERE nome = 'Suco de goiaba');

INSERT INTO produtos (nome, categoria, preco)
SELECT 'Suco de manga', 'BEBIDA', 7.00
WHERE NOT EXISTS (SELECT 1 FROM produtos WHERE nome = 'Suco de manga');