package io.github.nixel2007.familysearch.config;

import java.util.List;
import java.util.stream.Collectors;

import io.modelcontextprotocol.server.McpStatelessServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.Content;
import io.modelcontextprotocol.spec.McpSchema.TextContent;

import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Spring AI reports a failed tool as the exception message followed by the message of its
 * root cause. An exception without a cause is its own root, so the text comes out twice.
 */
@Configuration(proxyBeanMethods = false)
class ToolErrorConfiguration {

	@Bean
	static BeanPostProcessor singleErrorMessage() {
		return new BeanPostProcessor() {

			@Override
			public Object postProcessAfterInitialization(Object bean, String beanName) {
				if (bean instanceof List<?> list && !list.isEmpty()
						&& list.stream().allMatch(SyncToolSpecification.class::isInstance)) {
					return list.stream()
						.map(SyncToolSpecification.class::cast)
						.map(ToolErrorConfiguration::withSingleErrorMessage)
						.toList();
				}
				return bean;
			}

		};
	}

	private static SyncToolSpecification withSingleErrorMessage(SyncToolSpecification tool) {
		return new SyncToolSpecification(tool.tool(), (context, request) -> {
			CallToolResult result = tool.callHandler().apply(context, request);
			return Boolean.TRUE.equals(result.isError()) ? withoutRepeatedLines(result) : result;
		});
	}

	private static CallToolResult withoutRepeatedLines(CallToolResult result) {
		List<Content> content = result.content().stream().map(ToolErrorConfiguration::withoutRepeatedLines).toList();
		return CallToolResult.builder().content(content).isError(true).build();
	}

	private static Content withoutRepeatedLines(Content content) {
		return (content instanceof TextContent text)
				? TextContent.builder(text.text().lines().distinct().collect(Collectors.joining("\n"))).build()
				: content;
	}

}
