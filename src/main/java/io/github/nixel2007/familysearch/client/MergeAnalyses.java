package io.github.nixel2007.familysearch.client;

import java.util.List;

import io.github.nixel2007.familysearch.client.GedcomxDocument.ResourceReference;

/**
 * What FamilySearch says about a possible merge.
 */
record MergeAnalyses(List<MergeAnalysis> mergeAnalyses) {

	static final MergeAnalyses EMPTY = new MergeAnalyses(null);

	MergeAnalyses {
		mergeAnalyses = (mergeAnalyses != null) ? mergeAnalyses : List.of();
	}

	/**
	 * Every resource is an address that goes back into the merge exactly as it came.
	 */
	record MergeAnalysis(List<ResourceReference> survivorResources, List<ResourceReference> duplicateResources,
			List<ConflictingResources> conflictingResources) {

		MergeAnalysis {
			survivorResources = (survivorResources != null) ? survivorResources : List.of();
			duplicateResources = (duplicateResources != null) ? duplicateResources : List.of();
			conflictingResources = (conflictingResources != null) ? conflictingResources : List.of();
		}

	}

	record ConflictingResources(ResourceReference survivorResource, ResourceReference duplicateResource) {
	}

}
