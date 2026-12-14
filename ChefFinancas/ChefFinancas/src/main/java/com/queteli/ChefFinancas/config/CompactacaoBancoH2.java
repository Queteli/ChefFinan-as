package com.queteli.ChefFinancas.config;

import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Compacta o arquivo do banco H2 quando o sistema inicia, antes de qualquer uso.
 *
 * O banco é aberto com REUSE_SPACE=FALSE: cada gravação vai para o fim do arquivo, o que garante
 * que vendas, pagamentos e saídas não se percam se o sistema for fechado à força (fechar o terminal
 * pelo X, parar pela IDE, queda de energia). Em troca, o arquivo cresce um pouco a cada gravação;
 * esta compactação devolve esse espaço a cada inicialização.
 *
 * Se o arquivo estiver aberto por outra instância do sistema, a compactação é ignorada.
 */
@Component
public class CompactacaoBancoH2 implements BeanPostProcessor {
	private static final Logger LOG = LoggerFactory.getLogger(CompactacaoBancoH2.class);
	private static final String PREFIXO_ARQUIVO = "jdbc:h2:file:";

	@Override
	public Object postProcessBeforeInitialization(Object bean, String beanName) {
		if (bean instanceof HikariDataSource dataSource) {
			compactar(dataSource.getJdbcUrl(), dataSource.getUsername(), dataSource.getPassword());
		}
		return bean;
	}

	/** Compacta o banco H2 em arquivo indicado pela URL. Retorna true se compactou. */
	public static boolean compactar(String url, String usuario, String senha) {
		if (url == null || !url.toLowerCase(Locale.ROOT).startsWith(PREFIXO_ARQUIVO)) {
			return false;
		}
		String urlExclusiva = urlSemModoServidor(url) + ";IFEXISTS=TRUE";
		long inicio = System.currentTimeMillis();
		try (Connection conexao = DriverManager.getConnection(urlExclusiva, usuario, senha == null ? "" : senha);
				Statement comando = conexao.createStatement()) {
			if (outrasSessoesAbertas(comando)) {
				LOG.info("Compactação do banco ignorada: o banco já está em uso.");
				return false;
			}
			comando.execute("SHUTDOWN COMPACT");
			LOG.info("Banco de dados compactado em {} ms.", System.currentTimeMillis() - inicio);
			return true;
		} catch (SQLException exception) {
			// Banco ainda não existe (primeira execução) ou já está aberto por outra instância: segue sem compactar.
			LOG.info("Compactação do banco ignorada: {}", exception.getMessage().split("\n")[0]);
			return false;
		}
	}

	/** Há outra conexão no mesmo banco (no mesmo processo)? Nesse caso, desligá-lo derrubaria quem o está usando. */
	private static boolean outrasSessoesAbertas(Statement comando) throws SQLException {
		try (ResultSet sessoes = comando.executeQuery("SELECT COUNT(*) FROM INFORMATION_SCHEMA.SESSIONS")) {
			return sessoes.next() && sessoes.getInt(1) > 1;
		}
	}

	/** Remove AUTO_SERVER para abrir o arquivo com acesso exclusivo, sem conectar a outra instância em execução. */
	static String urlSemModoServidor(String url) {
		String[] partes = url.split(";");
		return partes[0] + Arrays.stream(partes).skip(1)
				.filter(parte -> !parte.isBlank())
				.filter(parte -> !parte.toUpperCase(Locale.ROOT).startsWith("AUTO_SERVER"))
				.map(parte -> ";" + parte)
				.collect(Collectors.joining());
	}
}
