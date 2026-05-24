package main

import (
	"encoding/json"
	"math/rand"
	"testing"

	"DataCollectGatewayGo/internal"
)

func TestRandomPayloadGeneratesSupportedEvents(t *testing.T) {
	rng := rand.New(rand.NewSource(1))
	seen := make(map[string]bool)

	for i := 0; i < 100; i++ {
		payload := randomPayload(rng)

		var event reportEvent
		if err := json.Unmarshal(payload, &event); err != nil {
			t.Fatalf("random payload is not valid JSON: %v", err)
		}

		seen[event.EventType] = true
		if event.UserID == "" {
			t.Fatalf("expected userId, got %+v", event)
		}
		if event.Timestamp <= 0 {
			t.Fatalf("expected positive timestamp, got %+v", event)
		}

		switch event.EventType {
		case internal.EventTypeUserRegister, internal.EventTypeUserLogin:
			if event.Source != "user-service" {
				t.Fatalf("expected user-service source, got %+v", event)
			}
			if event.TokensUsed != 0 || event.Model != "" || event.ResponseTime != 0 {
				t.Fatalf("user event should not include conversation fields, got %+v", event)
			}
		case internal.EventTypeConversation:
			if event.Source != "agent-service" {
				t.Fatalf("expected agent-service source, got %+v", event)
			}
			if event.TokensUsed <= 0 || event.Model == "" || event.ResponseTime <= 0 {
				t.Fatalf("conversation event missing conversation fields, got %+v", event)
			}
		default:
			t.Fatalf("unsupported eventType generated: %q", event.EventType)
		}
	}

	for _, eventType := range eventTypes {
		if !seen[eventType] {
			t.Fatalf("expected to generate eventType %q", eventType)
		}
	}
}
