package ai.engine;

final class SearchMetrics {
    private long nodesVisited;
    private long cutoffs;
    private long prunedSiblingBranches;

    void visitNode() { nodesVisited++; }

    void cutoff(long prunedSiblings) {
        if (prunedSiblings > 0) {
            cutoffs++;
            prunedSiblingBranches += prunedSiblings;
        }
    }

    long nodesVisited() { return nodesVisited; }
    long cutoffs() { return cutoffs; }
    long prunedSiblingBranches() { return prunedSiblingBranches; }
}
