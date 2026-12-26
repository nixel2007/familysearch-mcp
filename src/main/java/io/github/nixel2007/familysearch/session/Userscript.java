package io.github.nixel2007.familysearch.session;

import java.net.URI;
import java.util.Locale;
import java.util.Map;

import io.github.nixel2007.familysearch.config.AppProperties;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;

import org.springframework.stereotype.Component;

/**
 * The browser script that sends the owner's FamilySearch token to this server.
 */
@Component
class Userscript {

	static final String TEMPLATE = "familysearch.user.js";

	private final ITemplateEngine templates;

	private final AppProperties properties;

	Userscript(ITemplateEngine templates, AppProperties properties) {
		this.templates = templates;
		this.properties = properties;
	}

	String render() {
		String publicUrl = this.properties.publicUrl();
		return this.templates.process(TEMPLATE, new Context(Locale.ROOT, Map.of("publicUrl", publicUrl, "host",
				URI.create(publicUrl).getHost(), "uploadKey", this.properties.uploadKey())));
	}

}
