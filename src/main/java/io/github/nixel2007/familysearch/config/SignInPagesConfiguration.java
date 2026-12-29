package io.github.nixel2007.familysearch.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
class SignInPagesConfiguration implements WebMvcConfigurer {

	/**
	 * Asks for the password.
	 */
	static final String LOGIN = "/login";

	/**
	 * Explains why Google did not help.
	 */
	static final String REFUSED = "/sign-in-refused";

	private final AppProperties properties;

	SignInPagesConfiguration(AppProperties properties) {
		this.properties = properties;
	}

	@Override
	public void addViewControllers(ViewControllerRegistry registry) {
		if (this.properties.hasPassword()) {
			registry.addViewController(LOGIN).setViewName("login");
		}
		else {
			registry.addViewController(REFUSED).setViewName("sign-in-refused");
		}
	}

}
