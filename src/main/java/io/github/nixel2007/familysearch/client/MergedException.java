package io.github.nixel2007.familysearch.client;

import java.util.Optional;

/**
 * The person was merged into another one.
 */
class MergedException extends FamilySearchException {

	private final String survivorId;

	/**
	 * @param survivorId the other person, or {@code null} if FamilySearch did not name them
	 */
	MergedException(String survivorId) {
		super(Reason.MERGED, "This person was merged into another one, now "
				+ ((survivorId != null) ? survivorId : "a profile that FamilySearch did not name") + ".");
		this.survivorId = survivorId;
	}

	Optional<String> survivorId() {
		return Optional.ofNullable(this.survivorId);
	}

}
