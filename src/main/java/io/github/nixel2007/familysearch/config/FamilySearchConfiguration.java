package io.github.nixel2007.familysearch.config;

import java.net.http.HttpClient;
import java.time.Duration;

import io.github.nixel2007.familysearch.client.FamilySearchClient;
import io.github.nixel2007.familysearch.client.FamilySearchEditor;
import io.github.nixel2007.familysearch.client.FamilySearchHistory;
import io.github.nixel2007.familysearch.client.FamilySearchMemories;
import io.github.nixel2007.familysearch.client.FamilySearchMerge;
import io.github.nixel2007.familysearch.client.FamilySearchPeople;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AppProperties.class)
@EnableScheduling
class FamilySearchConfiguration {

	@Bean
	FamilySearchClient familySearchClient() {
		return new FamilySearchClient(restClient());
	}

	@Bean
	FamilySearchPeople familySearchPeople() {
		return new FamilySearchPeople(restClient());
	}

	@Bean
	FamilySearchEditor familySearchEditor() {
		return new FamilySearchEditor(restClient());
	}

	@Bean
	FamilySearchMerge familySearchMerge() {
		return new FamilySearchMerge(restClient());
	}

	@Bean
	FamilySearchMemories familySearchMemories() {
		return new FamilySearchMemories(restClient());
	}

	@Bean
	FamilySearchHistory familySearchHistory() {
		return new FamilySearchHistory(restClient());
	}

	private static RestClient restClient() {
		// Redirects are not followed: a 301 means the person was merged into another one
		HttpClient httpClient = HttpClient.newBuilder()
			.followRedirects(HttpClient.Redirect.NEVER)
			.connectTimeout(Duration.ofSeconds(10))
			.build();
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout(Duration.ofSeconds(30));
		return RestClient.builder()
			.baseUrl("https://api.familysearch.org")
			.requestFactory(requestFactory)
			.defaultHeader(HttpHeaders.USER_AGENT, "familysearch-mcp (+https://github.com/nixel2007/familysearch-mcp)")
			.build();
	}

}
