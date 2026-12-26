package io.github.nixel2007.familysearch.store;

import java.util.Optional;

/**
 * Секреты сервера, которые должны пережить перезапуск.
 */
public interface SecretStore {

	Optional<String> find(String name);

	void save(String name, String value);

	void delete(String name);

}
