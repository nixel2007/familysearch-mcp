package io.github.nixel2007.familysearch.config;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import io.modelcontextprotocol.server.McpStatelessServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.Content;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.Tool;

import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Changes in the tools that Spring AI makes from the annotated methods.
 */
@Configuration(proxyBeanMethods = false)
class ToolConfiguration {

	@Bean
	static BeanPostProcessor toolAdjustments() {
		return new BeanPostProcessor() {

			@Override
			public Object postProcessAfterInitialization(Object bean, String beanName) {
				if (bean instanceof List<?> list && !list.isEmpty()
						&& list.stream().allMatch(SyncToolSpecification.class::isInstance)) {
					return list.stream()
						.map(SyncToolSpecification.class::cast)
						.map((tool) -> new SyncToolSpecification(withStrictInput(tool.tool()),
								withSingleErrorMessage(tool).callHandler()))
						.toList();
				}
				return bean;
			}

		};
	}

	/**
	 * The generated schema lets through arguments the tool does not have, so a misspelled
	 * one would be lost silently, and takes a blank text for a required one.
	 */
	private static Tool withStrictInput(Tool tool) {
		Map<String, Object> schema = new LinkedHashMap<>(tool.inputSchema());
		schema.put("additionalProperties", false);
		if (schema.get("required") instanceof List<?> required && schema.get("properties") instanceof Map<?, ?> all) {
			Map<Object, Object> properties = new LinkedHashMap<>(all);
			required.forEach((name) -> properties.computeIfPresent(name, (key, property) -> notBlank(property)));
			schema.put("properties", properties);
		}
		return new Tool(tool.name(), tool.title(), tool.description(), schema, tool.outputSchema(), tool.annotations(),
				tool.meta(), tool.icons());
	}

	private static Object notBlank(Object property) {
		if (!(property instanceof Map<?, ?> described) || !"string".equals(described.get("type"))) {
			return property;
		}
		Map<Object, Object> strict = new LinkedHashMap<>(described);
		strict.putIfAbsent("pattern", "\\S");
		return strict;
	}

	/**
	 * Spring AI reports a failed tool as the exception message followed by the message of
	 * its root cause. An exception without a cause is its own root, so the text comes out
	 * twice.
	 */
	private static SyncToolSpecification withSingleErrorMessage(SyncToolSpecification tool) {
		return new SyncToolSpecification(tool.tool(), (context, request) -> {
			CallToolResult result = tool.callHandler().apply(context, request);
			return Boolean.TRUE.equals(result.isError()) ? withoutRepeatedLines(result) : result;
		});
	}

	private static CallToolResult withoutRepeatedLines(CallToolResult result) {
		List<Content> content = result.content().stream().map(ToolConfiguration::withoutRepeatedLines).toList();
		return CallToolResult.builder().content(content).isError(true).build();
	}

	private static Content withoutRepeatedLines(Content content) {
		return (content instanceof TextContent text)
				? TextContent.builder(text.text().lines().distinct().collect(Collectors.joining("\n"))).build()
				: content;
	}

}
