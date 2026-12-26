package io.github.nixel2007.familysearch.store;

import java.util.Optional;

import org.springframework.jdbc.core.JdbcOperations;

/**
 * Keeps secrets in the database. It is the database that encrypts them, not this class:
 * the whole file is encrypted.
 */
class JdbcSecretStore implements SecretStore {

	private final JdbcOperations jdbc;

	JdbcSecretStore(JdbcOperations jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Optional<String> find(String name) {
		return this.jdbc.queryForList("SELECT content FROM secret WHERE name = ?", String.class, name)
			.stream()
			.findFirst();
	}

	@Override
	public void save(String name, String value) {
		this.jdbc.update("MERGE INTO secret (name, content) KEY (name) VALUES (?, ?)", name, value);
	}

	@Override
	public void delete(String name) {
		this.jdbc.update("DELETE FROM secret WHERE name = ?", name);
	}

}
