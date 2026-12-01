package it.sepel.ai.search;

import java.util.List;

@FunctionalInterface
public interface GeneratoreEmbeddingDomandaAI {

    List<Float> genera(String testo) throws Exception;
}
