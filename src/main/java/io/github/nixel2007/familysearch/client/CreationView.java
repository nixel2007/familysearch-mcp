package io.github.nixel2007.familysearch.client;

import java.util.List;

import io.github.nixel2007.familysearch.client.MatchesView.Duplicate;

/**
 * What came of creating a person. Without an {@code id} nobody was created, because
 * FamilySearch found {@code possibleDuplicates}.
 */
public record CreationView(String done, String id, List<Duplicate> possibleDuplicates) {
}
