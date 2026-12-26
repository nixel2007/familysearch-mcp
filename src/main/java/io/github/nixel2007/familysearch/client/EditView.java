package io.github.nixel2007.familysearch.client;

/**
 * Что передаётся на запись и что возвращается после неё. При изменении существующего
 * {@code null} оставляет поле как было, а пустая строка его очищает.
 */
public final class EditView {

	private EditView() {
	}

	/**
	 * {@code dateFormal} — дата в формате GEDCOM X, например {@code +1910-02-06}.
	 */
	public record Fact(String type, String date, String dateFormal, String place, String value) {
	}

	public record Name(String type, String given, String surname, Boolean preferred) {
	}

	public record NewPerson(String given, String surname, String sex, boolean living, Fact birth, Fact death) {
	}

	public record Source(String title, String url, String citation, String note) {
	}

	/**
	 * {@code before} — прежнее содержимое, чтобы правку можно было вернуть.
	 */
	public record Result(String done, String id, String before) {
	}

}
