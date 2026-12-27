package io.github.nixel2007.familysearch.client;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonInclude.Include;
import io.github.nixel2007.familysearch.client.MatchesView.Duplicate;
import org.jspecify.annotations.Nullable;

/**
 * What came of creating a person. Without an {@code id} nobody was created, because
 * FamilySearch found {@code possibleDuplicates}.
 */
@JsonInclude(Include.NON_NULL)
public record CreationView(String done, @Nullable String id, List<Duplicate> possibleDuplicates) {
}
