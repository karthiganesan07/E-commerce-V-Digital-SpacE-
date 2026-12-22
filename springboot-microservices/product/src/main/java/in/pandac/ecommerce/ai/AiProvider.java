package in.pandac.ecommerce.ai;

import java.util.Optional;

public interface AiProvider {

    String getMode();

    boolean isAvailable();

    Optional<String> generateText(String systemInstruction, String userPrompt);
}
