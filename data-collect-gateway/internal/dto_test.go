package internal

import "testing"

func TestMessageCleanAndValidateTrimsFields(t *testing.T) {
	tokensUsed := int64(150)
	responseTime := int64(860)
	message := Message{
		Source:       " agent-service ",
		UserId:       " u1 ",
		EventType:    " conversation ",
		ItemId:       " item1 ",
		TokensUsed:   &tokensUsed,
		Model:        " deepseek-v4-flash ",
		ResponseTime: &responseTime,
		Timestamp:    1,
	}

	if err := message.CleanAndValidate(); err != nil {
		t.Fatalf("expected valid message, got %v", err)
	}
	if message.Source != "agent-service" || message.UserId != "u1" || message.EventType != "conversation" || message.ItemId != "item1" || message.Model != "deepseek-v4-flash" {
		t.Fatalf("message fields were not trimmed: %+v", message)
	}
}

func TestMessageCleanAndValidateAcceptsDocumentedEventTypes(t *testing.T) {
	tokensUsed := int64(150)
	tests := []struct {
		name    string
		message Message
	}{
		{name: "user register", message: Message{UserId: "u1", EventType: EventTypeUserRegister, Timestamp: 1}},
		{name: "user login", message: Message{UserId: "u1", EventType: EventTypeUserLogin, Timestamp: 1}},
		{name: "conversation", message: Message{UserId: "u1", EventType: EventTypeConversation, TokensUsed: &tokensUsed, Timestamp: 1}},
		{name: "legacy event conversation", message: Message{UserId: "u1", Event: EventTypeConversation, TokensUsed: &tokensUsed, Timestamp: 1}},
	}

	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			if err := tt.message.CleanAndValidate(); err != nil {
				t.Fatalf("expected valid message, got %v", err)
			}
		})
	}
}

func TestMessageCleanAndValidateRejectsInvalidMessage(t *testing.T) {
	tokensUsed := int64(150)
	tests := []struct {
		name    string
		message Message
	}{
		{name: "empty user id", message: Message{EventType: EventTypeUserLogin, Timestamp: 1}},
		{name: "empty event type", message: Message{UserId: "u1", Timestamp: 1}},
		{name: "unsupported event type", message: Message{UserId: "u1", EventType: "click", Timestamp: 1}},
		{name: "conversation missing tokens", message: Message{UserId: "u1", EventType: EventTypeConversation, Timestamp: 1}},
		{name: "zero timestamp", message: Message{UserId: "u1", EventType: EventTypeConversation, TokensUsed: &tokensUsed}},
	}

	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			if err := tt.message.CleanAndValidate(); err == nil {
				t.Fatal("expected validation error")
			}
		})
	}
}

func TestMessageCleanAndValidateNormalizesNegativeConversationTokens(t *testing.T) {
	tokensUsed := int64(-1)
	message := Message{UserId: "u1", EventType: EventTypeConversation, TokensUsed: &tokensUsed, Timestamp: 1}

	if err := message.CleanAndValidate(); err != nil {
		t.Fatalf("expected valid message, got %v", err)
	}
	if *message.TokensUsed != 0 {
		t.Fatalf("expected negative tokensUsed to be normalized to 0, got %d", *message.TokensUsed)
	}
}
