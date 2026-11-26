package it.sepel.ai.domain;

public class QueryAnalysis {

    public enum Type {
        NEW_QUESTION,
        FOLLOW_UP,
        CLARIFICATION
    }
    private Type type;
    private String searchQuery;

    public Type getType() {
        return type;
    }

    public void setType(Type type) {
        this.type = type;
    }

    public String getSearchQuery() {
        return searchQuery;
    }

    public void setSearchQuery(String searchQuery) {
        this.searchQuery = searchQuery;
    }
}
