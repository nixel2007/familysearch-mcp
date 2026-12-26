package io.github.nixel2007.familysearch.store;

import java.util.Optional;

/**
 * Server secrets that must survive a restart.
 */
public interface SecretStore {

	Optional<String> find(String name);

	void save(String name, String value);

	void delete(String name);

}
