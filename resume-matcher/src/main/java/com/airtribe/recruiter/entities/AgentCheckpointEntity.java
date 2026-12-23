package com.airtribe.recruiter.entities;

import io.micronaut.serde.annotation.Serdeable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.time.Instant;

@Serdeable
@Entity
@Table(
        name = "agent_checkpoints",
        indexes = {
                @Index(name = "idx_checkpoint_session_step", columnList = "session_id, step_index")
        }
)
public class AgentCheckpointEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "checkpoint_id", nullable = false, updatable = false)
    private String checkpointId;

    @Column(name = "session_id", nullable = false)
    private String sessionId;

    @Column(name = "node_name", nullable = false)
    private String nodeName;

    @Column(name = "step_index", nullable = false)
    private int stepIndex;

    @Column(name = "serialized_state_json", columnDefinition = "TEXT", nullable = false)
    private String serializedStateJson;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public AgentCheckpointEntity() {}

    public String getCheckpointId() { return checkpointId; }
    public void setCheckpointId(String checkpointId) { this.checkpointId = checkpointId; }

    public String getSessionId() { return sessionId; }
    public void setSessionId(String sessionId) { this.sessionId = sessionId; }

    public String getNodeName() { return nodeName; }
    public void setNodeName(String nodeName) { this.nodeName = nodeName; }

    public int getStepIndex() { return stepIndex; }
    public void setStepIndex(int stepIndex) { this.stepIndex = stepIndex; }

    public String getSerializedStateJson() { return serializedStateJson; }
    public void setSerializedStateJson(String serializedStateJson) { this.serializedStateJson = serializedStateJson; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
