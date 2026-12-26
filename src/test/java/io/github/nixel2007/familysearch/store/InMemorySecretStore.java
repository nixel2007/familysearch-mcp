package io.github.nixel2007.familysearch.store;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class InMemorySecretStore implements SecretStore {

	private final Map<String, String> values = new ConcurrentHashMap<>();

	@Override
	public Optional<String> find(String name) {
		return Optional.ofNullable(this.values.get(name));
	}

	@Override
	public void save(String name, String value) {
		this.values.put(name, value);
	}

	@Override
	public void delete(String name) {
		this.values.remove(name);
	}

}
