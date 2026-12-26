package io.github.nixel2007.familysearch.session;

import java.net.URI;
import java.util.Locale;
import java.util.Map;

import io.github.nixel2007.familysearch.config.AppProperties;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;

import org.springframework.stereotype.Component;

/**
 * The browser script that sends a person's FamilySearch token to this server.
 */
@Component
class Userscript {

	static final String TEMPLATE = "familysearch.user.js";

	private final ITemplateEngine templates;

	private final AppProperties properties;

	private final UploadKeys keys;

	Userscript(ITemplateEngine templates, AppProperties properties, UploadKeys keys) {
		this.templates = templates;
		this.properties = properties;
		this.keys = keys;
	}

	String render(String email) {
		String publicUrl = this.properties.publicUrl();
		return this.templates.process(TEMPLATE, new Context(Locale.ROOT, Map.of("publicUrl", publicUrl, "host",
				URI.create(publicUrl).getHost(), "uploadKey", this.keys.of(email))));
	}

}
