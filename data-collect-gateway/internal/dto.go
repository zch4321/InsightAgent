package internal

import (
	"errors"
	"fmt"
	"strings"
)

const (
	EventTypeUserRegister = "user_register"
	EventTypeUserLogin    = "user_login"
	EventTypeConversation = "conversation"
)

type Message struct {
	Source       string `json:"source,omitempty"`
	UserId       string `json:"userId"`
	EventType    string `json:"eventType"`
	Event        string `json:"event,omitempty"`
	ItemId       string `json:"itemId,omitempty"`
	TokensUsed   *int64 `json:"tokensUsed,omitempty"`
	Model        string `json:"model,omitempty"`
	ResponseTime *int64 `json:"responseTime,omitempty"`
	Timestamp    int64  `json:"timestamp"`
}

func (m *Message) CleanAndValidate() error {
	m.Source = strings.TrimSpace(m.Source)
	m.UserId = strings.TrimSpace(m.UserId)
	m.EventType = strings.TrimSpace(m.EventType)
	m.Event = strings.TrimSpace(m.Event)
	m.ItemId = strings.TrimSpace(m.ItemId)
	m.Model = strings.TrimSpace(m.Model)

	if m.EventType == "" && m.Event != "" {
		m.EventType = m.Event
	}

	if m.UserId == "" {
		return errors.New("userId is required")
	}
	if m.EventType == "" {
		return errors.New("eventType is required")
	}
	if !isSupportedEventType(m.EventType) {
		return fmt.Errorf("unsupported eventType: %s", m.EventType)
	}
	if m.EventType == EventTypeConversation {
		if m.TokensUsed == nil {
			return errors.New("tokensUsed is required for conversation event")
		}
		if *m.TokensUsed < 0 {
			*m.TokensUsed = 0
		}
	}
	if m.Timestamp <= 0 {
		return errors.New("timestamp must be greater than 0")
	}

	return nil
}

func isSupportedEventType(eventType string) bool {
	switch eventType {
	case EventTypeUserRegister, EventTypeUserLogin, EventTypeConversation:
		return true
	default:
		return false
	}
}
