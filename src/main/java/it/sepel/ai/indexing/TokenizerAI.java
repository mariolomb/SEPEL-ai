package it.sepel.ai.indexing;

import com.knuddels.jtokkit.Encodings;
import com.knuddels.jtokkit.api.Encoding;
import com.knuddels.jtokkit.api.EncodingType;
import com.knuddels.jtokkit.api.IntArrayList;
import org.springframework.stereotype.Component;

@Component
public class TokenizerAI {

    private final Encoding encoding = Encodings.newDefaultEncodingRegistry().getEncoding(EncodingType.CL100K_BASE);

    public int contaToken(String testo) {
        if (testo == null || testo.isEmpty()) {
            return 0;
        }
        return encoding.countTokensOrdinary(testo);
    }

    public IntArrayList codifica(String testo) {
        return encoding.encodeOrdinary(testo == null ? "" : testo);
    }

    public String decodifica(IntArrayList tokens) {
        return encoding.decode(tokens);
    }
}
