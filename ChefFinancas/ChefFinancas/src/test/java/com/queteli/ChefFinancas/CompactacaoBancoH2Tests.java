package com.queteli.ChefFinancas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.queteli.ChefFinancas.config.CompactacaoBancoH2;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;

class CompactacaoBancoH2Tests {
	@TempDir
	Path pasta;

	private String url() {
		return "jdbc:h2:file:" + pasta.resolve("banco").toAbsolutePath() + ";AUTO_SERVER=TRUE;REUSE_SPACE=FALSE";
	}

	private int contarLinhas(String url) throws Exception {
		try (Connection c = DriverManager.getConnection(url, "sa", "");
				ResultSet r = c.createStatement().executeQuery("SELECT COUNT(*) FROM itens")) {
			r.next();
			return r.getInt(1);
		}
	}

	@Test
	void compactaSemPerderDadosEReduzOArquivo() throws Exception {
		try (Connection c = DriverManager.getConnection(url(), "sa", "")) {
			c.createStatement().execute("CREATE TABLE itens (id INT PRIMARY KEY, texto VARCHAR(200))");
			for (int i = 0; i < 200; i++) {
				c.createStatement().execute("INSERT INTO itens VALUES (" + i + ", REPEAT('x', 150))");
			}
		}
		long antes = Files.size(pasta.resolve("banco.mv.db"));

		assertTrue(CompactacaoBancoH2.compactar(url(), "sa", ""));

		assertTrue(Files.size(pasta.resolve("banco.mv.db")) < antes, "O arquivo deve diminuir");
		assertEquals(200, contarLinhas(url()));
	}

	@Test
	void ignoraBancoQueAindaNaoExiste() {
		assertFalse(CompactacaoBancoH2.compactar(url(), "sa", ""));
		assertFalse(Files.exists(pasta.resolve("banco.mv.db")), "Não deve criar um banco vazio");
	}

	@Test
	void ignoraBancoEmUsoPorOutraInstancia() throws Exception {
		try (Connection emUso = DriverManager.getConnection(url(), "sa", "")) {
			emUso.createStatement().execute("CREATE TABLE itens (id INT PRIMARY KEY, texto VARCHAR(200))");
			emUso.createStatement().execute("INSERT INTO itens VALUES (1, 'a')");
			assertFalse(CompactacaoBancoH2.compactar(url(), "sa", ""));
			ResultSet r = emUso.createStatement().executeQuery("SELECT COUNT(*) FROM itens");
			r.next();
			assertEquals(1, r.getInt(1), "A instância em uso continua funcionando");
		}
	}

	@Test
	void ignoraBancoEmMemoria() {
		assertFalse(CompactacaoBancoH2.compactar("jdbc:h2:mem:qualquer", "sa", ""));
	}
}
