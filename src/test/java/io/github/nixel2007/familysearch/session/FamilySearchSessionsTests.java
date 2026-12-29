package io.github.nixel2007.familysearch.session;

import java.util.Set;

import io.github.nixel2007.familysearch.client.FamilySearchClient;
import io.github.nixel2007.familysearch.client.FamilySearchException;
import io.github.nixel2007.familysearch.client.FamilySearchException.Reason;
import io.github.nixel2007.familysearch.config.AppProperties;
import io.github.nixel2007.familysearch.store.InMemorySecretStore;
import io.github.nixel2007.familysearch.store.SecretStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class FamilySearchSessionsTests {

	private static final String ANNA = "anna@gmail.com";

	private static final String BORIS = "boris@gmail.com";

	private static final String TOKEN = "p0-AbCdEfGhIjKlMnOp.123_~";

	private final FamilySearchClient client = mock(FamilySearchClient.class);

	private final SecretStore store = new InMemorySecretStore();

	private final FamilySearchSessions sessions = start(ANNA, BORIS);

	private FamilySearchSessions start(String... allowed) {
		return new FamilySearchSessions(this.client, this.store,
				new AppProperties("http://localhost", null, new AppProperties.Google("id", "secret"), Set.of(allowed),
						"test-client-secret-1234567890", "data"));
	}

	private void assertNoSession(FamilySearchSessions sessions, String email) {
		assertThatExceptionOfType(FamilySearchException.class).isThrownBy(() -> sessions.token(email))
			.withMessageContaining("sign in to familysearch.org again")
			.satisfies((ex) -> assertThat(ex.reason()).isEqualTo(Reason.NO_SESSION));
	}

	@Test
	void restoresTokensAfterRestart() {
		given(this.client.currentUser(any())).willReturn("someone");
		this.sessions.replace(ANNA, TOKEN);
		this.sessions.replace(BORIS, TOKEN + "b");

		FamilySearchSessions restarted = start(ANNA, BORIS);
		assertThat(restarted.token(ANNA)).isEqualTo(TOKEN);
		assertThat(restarted.token(BORIS)).isEqualTo(TOKEN + "b");
	}

	@Test
	void doesNotRestoreTokenOfRemovedPerson() {
		given(this.client.currentUser(TOKEN)).willReturn("anna");
		this.sessions.replace(ANNA, TOKEN);

		assertNoSession(start(BORIS), ANNA);
	}

	@Test
	void doesNotRestoreExpiredToken() {
		given(this.client.currentUser(TOKEN)).willReturn("anna")
			.willThrow(new FamilySearchException(Reason.SESSION_EXPIRED, "401"));
		this.sessions.replace(ANNA, TOKEN);
		this.sessions.keepAlive();

		assertNoSession(start(ANNA), ANNA);
	}

	@Test
	void hasNoTokenAtFirstAndDoesNotLendSomeoneElses() {
		given(this.client.currentUser(TOKEN)).willReturn("anna");
		this.sessions.replace(ANNA, TOKEN);

		assertNoSession(this.sessions, BORIS);
	}

	@Test
	void keepsVerifiedTokenWhateverTheCaseOfTheAddress() {
		given(this.client.currentUser(TOKEN)).willReturn("anna");

		assertThat(this.sessions.replace("Anna@Gmail.com", "  " + TOKEN + "\n")).isEqualTo("anna");
		assertThat(this.sessions.token(ANNA)).isEqualTo(TOKEN);
	}

	@Test
	void keepsOldTokenWhenNewOneIsRejected() {
		given(this.client.currentUser(TOKEN)).willReturn("anna");
		given(this.client.currentUser(TOKEN + "x"))
			.willThrow(new FamilySearchException(Reason.SESSION_EXPIRED, "expired"));
		this.sessions.replace(ANNA, TOKEN);

		assertThatExceptionOfType(FamilySearchException.class)
			.isThrownBy(() -> this.sessions.replace(ANNA, TOKEN + "x"));
		assertThat(this.sessions.token(ANNA)).isEqualTo(TOKEN);
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = { "", "short", "with space inside token", "p0-line\r\nX-Header: injected" })
	void refusesMalformedTokenWithoutCallingFamilySearch(String token) {
		assertThatIllegalArgumentException().isThrownBy(() -> this.sessions.replace(ANNA, token));
		verify(this.client, never()).currentUser(any());
	}

	@Test
	void keepAliveTouchesFamilySearchOnlyWithToken() {
		this.sessions.keepAlive();
		verify(this.client, never()).currentUser(any());

		given(this.client.currentUser(TOKEN)).willReturn("anna");
		this.sessions.replace(ANNA, TOKEN);
		this.sessions.keepAlive();
		verify(this.client, times(2)).currentUser(TOKEN);
	}

	@Test
	void keepAliveForgetsExpiredTokenButSurvivesOutage() {
		given(this.client.currentUser(TOKEN)).willReturn("anna")
			.willThrow(new FamilySearchException(Reason.UPSTREAM, "500"))
			.willThrow(new FamilySearchException(Reason.SESSION_EXPIRED, "401"));
		this.sessions.replace(ANNA, TOKEN);

		this.sessions.keepAlive();
		assertThat(this.sessions.token(ANNA)).isEqualTo(TOKEN);

		this.sessions.keepAlive();
		assertNoSession(this.sessions, ANNA);
	}

	@Test
	void expiredTokenOfOnePersonDoesNotAffectAnother() {
		given(this.client.currentUser(TOKEN)).willReturn("anna")
			.willThrow(new FamilySearchException(Reason.SESSION_EXPIRED, "401"));
		given(this.client.currentUser(TOKEN + "b")).willReturn("boris");
		this.sessions.replace(ANNA, TOKEN);
		this.sessions.replace(BORIS, TOKEN + "b");

		this.sessions.keepAlive();

		assertNoSession(this.sessions, ANNA);
		assertThat(this.sessions.token(BORIS)).isEqualTo(TOKEN + "b");
	}

}
