package io.github.nixel2007.familysearch.session;

import io.github.nixel2007.familysearch.client.FamilySearchClient;
import io.github.nixel2007.familysearch.client.FamilySearchException;
import io.github.nixel2007.familysearch.client.FamilySearchException.Reason;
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

class FamilySearchSessionTests {

	private static final String TOKEN = "p0-AbCdEfGhIjKlMnOp.123_~";

	private final FamilySearchClient client = mock(FamilySearchClient.class);

	private final SecretStore store = new InMemorySecretStore();

	private final FamilySearchSession session = new FamilySearchSession(this.client, this.store);

	@Test
	void restoresTokenAfterRestart() {
		given(this.client.currentUser(TOKEN)).willReturn("nixel2007");
		this.session.replace(TOKEN);

		assertThat(new FamilySearchSession(this.client, this.store).token()).isEqualTo(TOKEN);
	}

	@Test
	void doesNotRestoreExpiredToken() {
		given(this.client.currentUser(TOKEN)).willReturn("nixel2007")
			.willThrow(new FamilySearchException(Reason.SESSION_EXPIRED, "401"));
		this.session.replace(TOKEN);
		this.session.keepAlive();

		FamilySearchSession restarted = new FamilySearchSession(this.client, this.store);
		assertThatExceptionOfType(FamilySearchException.class).isThrownBy(restarted::token);
	}

	@Test
	void hasNoTokenAtFirst() {
		assertThatExceptionOfType(FamilySearchException.class).isThrownBy(this.session::token)
			.satisfies(ex -> assertThat(ex.reason()).isEqualTo(Reason.NO_SESSION));
	}

	@Test
	void keepsVerifiedToken() {
		given(this.client.currentUser(TOKEN)).willReturn("nixel2007");

		assertThat(this.session.replace("  " + TOKEN + "\n")).isEqualTo("nixel2007");
		assertThat(this.session.token()).isEqualTo(TOKEN);
	}

	@Test
	void keepsOldTokenWhenNewOneIsRejected() {
		given(this.client.currentUser(TOKEN)).willReturn("nixel2007");
		given(this.client.currentUser(TOKEN + "x"))
			.willThrow(new FamilySearchException(Reason.SESSION_EXPIRED, "expired"));
		this.session.replace(TOKEN);

		assertThatExceptionOfType(FamilySearchException.class).isThrownBy(() -> this.session.replace(TOKEN + "x"));
		assertThat(this.session.token()).isEqualTo(TOKEN);
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = { "", "short", "with space inside token", "p0-line\r\nX-Header: injected" })
	void refusesMalformedTokenWithoutCallingFamilySearch(String token) {
		assertThatIllegalArgumentException().isThrownBy(() -> this.session.replace(token));
		verify(this.client, never()).currentUser(any());
	}

	@Test
	void keepAliveTouchesFamilySearchOnlyWithToken() {
		this.session.keepAlive();
		verify(this.client, never()).currentUser(any());

		given(this.client.currentUser(TOKEN)).willReturn("nixel2007");
		this.session.replace(TOKEN);
		this.session.keepAlive();
		verify(this.client, times(2)).currentUser(TOKEN);
	}

	@Test
	void keepAliveForgetsExpiredTokenButSurvivesOutage() {
		given(this.client.currentUser(TOKEN)).willReturn("nixel2007")
			.willThrow(new FamilySearchException(Reason.UPSTREAM, "500"))
			.willThrow(new FamilySearchException(Reason.SESSION_EXPIRED, "401"));
		this.session.replace(TOKEN);

		this.session.keepAlive();
		assertThat(this.session.token()).isEqualTo(TOKEN);

		this.session.keepAlive();
		assertThatExceptionOfType(FamilySearchException.class).isThrownBy(this.session::token);
	}

}
