package io.github.nixel2007.familysearch.upload;

/**
 * The upload link was already used, has expired or never existed.
 */
public class UnknownUploadLinkException extends RuntimeException {

	UnknownUploadLinkException() {
		super("This link was already used or has expired. Ask for a new one with create_upload_link.");
	}

}
