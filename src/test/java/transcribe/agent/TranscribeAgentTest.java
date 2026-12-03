package transcribe.agent;

import com.google.adk.agents.BaseAgent;
import com.google.adk.agents.LlmAgent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class TranscribeAgentTest {

    @Test
    void buildCreatesConfiguredLlmAgent() {
        BaseAgent agent = TranscribeAgent.build();

        assertNotNull(agent);
        assertInstanceOf(LlmAgent.class, agent);
        assertEquals("agent-z-transcribe-podcast", agent.name());
        assertEquals("Transcribe Podcast", agent.description());
    }
}
