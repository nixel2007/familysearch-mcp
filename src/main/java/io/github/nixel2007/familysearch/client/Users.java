package io.github.nixel2007.familysearch.client;

import java.util.List;

record Users(List<User> users) {

	static final Users NONE = new Users(null);

	Users {
		users = (users != null) ? users : List.of();
	}

	record User(String id, String displayName) {
	}

}
