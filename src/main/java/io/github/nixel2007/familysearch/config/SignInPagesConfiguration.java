package io.github.nixel2007.familysearch.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
class SignInPagesConfiguration implements WebMvcConfigurer {

	static final String REFUSED = "/sign-in-refused";

	@Override
	public void addViewControllers(ViewControllerRegistry registry) {
		registry.addViewController(REFUSED).setViewName("sign-in-refused");
	}

}
