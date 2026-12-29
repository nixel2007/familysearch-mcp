package io.github.nixel2007.familysearch.config;

import io.github.nixel2007.familysearch.client.FamilySearchException;
import io.github.nixel2007.familysearch.upload.UnknownUploadLinkException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Errors of the plain HTTP API. Tool errors go through MCP instead.
 */
@RestControllerAdvice(annotations = RestController.class)
class ApiErrors {

	@ExceptionHandler
	ProblemDetail badRequest(IllegalArgumentException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
	}

	@ExceptionHandler
	ProblemDetail unknownLink(UnknownUploadLinkException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
	}

	/**
	 * An expired session is not a failure of FamilySearch: the same token will never work.
	 * 401 is taken by a wrong upload key.
	 */
	@ExceptionHandler
	ProblemDetail refusedByFamilySearch(FamilySearchException ex) {
		HttpStatus status = (ex.reason() == FamilySearchException.Reason.SESSION_EXPIRED)
				? HttpStatus.UNPROCESSABLE_CONTENT : HttpStatus.BAD_GATEWAY;
		return ProblemDetail.forStatusAndDetail(status, ex.getMessage());
	}

}
