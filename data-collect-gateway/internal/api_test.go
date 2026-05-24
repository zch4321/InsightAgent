package internal

import (
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"github.com/gin-gonic/gin"
)

func TestDataCollectGatewayCollectAndStats(t *testing.T) {
	gin.SetMode(gin.TestMode)

	queue := make(chan *Message, 2)
	stats := NewStats()
	gateway := NewDataCollectGateway(queue, stats)

	router := gin.New()
	router.POST("/collect", gateway.Collect)
	router.GET("/stats", gateway.StatsHandler)
	router.GET("/health", gateway.Health)

	request := httptest.NewRequest(http.MethodPost, "/collect", strings.NewReader(`{"source":"agent-service","userId":"u1","eventType":"conversation","tokensUsed":150,"model":"deepseek-v4-flash","responseTime":860,"timestamp":1}`))
	request.Header.Set("Content-Type", "application/json")
	response := httptest.NewRecorder()
	router.ServeHTTP(response, request)

	if response.Code != http.StatusAccepted {
		t.Fatalf("expected 202, got %d", response.Code)
	}
	queued := <-queue
	if queued.EventType != EventTypeConversation || queued.TokensUsed == nil || *queued.TokensUsed != 150 {
		t.Fatalf("unexpected queued message: %+v", queued)
	}

	statsRequest := httptest.NewRequest(http.MethodGet, "/stats", nil)
	statsResponse := httptest.NewRecorder()
	router.ServeHTTP(statsResponse, statsRequest)

	if statsResponse.Code != http.StatusOK {
		t.Fatalf("expected stats 200, got %d", statsResponse.Code)
	}

	var snapshot StatsSnapshot
	if err := json.Unmarshal(statsResponse.Body.Bytes(), &snapshot); err != nil {
		t.Fatalf("failed to decode stats response: %v", err)
	}
	if snapshot.Received != 1 || snapshot.Accepted != 1 || snapshot.QueueLength != 0 || snapshot.QueueCapacity != 2 {
		t.Fatalf("unexpected stats snapshot: %+v", snapshot)
	}

	healthRequest := httptest.NewRequest(http.MethodGet, "/health", nil)
	healthResponse := httptest.NewRecorder()
	router.ServeHTTP(healthResponse, healthRequest)

	if healthResponse.Code != http.StatusOK {
		t.Fatalf("expected health 200, got %d", healthResponse.Code)
	}
}

func TestDataCollectGatewayReportAcceptsSupportedEvents(t *testing.T) {
	gin.SetMode(gin.TestMode)

	queue := make(chan *Message, 3)
	stats := NewStats()
	gateway := NewDataCollectGateway(queue, stats)

	router := gin.New()
	router.POST("/report", gateway.Collect)

	tests := []struct {
		name          string
		body          string
		expectedEvent string
	}{
		{
			name:          "user register",
			body:          `{"source":"user-service","userId":"u1","eventType":"user_register","timestamp":1}`,
			expectedEvent: EventTypeUserRegister,
		},
		{
			name:          "user login",
			body:          `{"source":"user-service","userId":"u2","eventType":"user_login","timestamp":2}`,
			expectedEvent: EventTypeUserLogin,
		},
		{
			name:          "conversation",
			body:          `{"source":"agent-service","userId":"u3","eventType":"conversation","tokensUsed":150,"model":"deepseek-v4-flash","responseTime":860,"timestamp":3}`,
			expectedEvent: EventTypeConversation,
		},
	}

	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			request := httptest.NewRequest(http.MethodPost, "/report", strings.NewReader(tt.body))
			request.Header.Set("Content-Type", "application/json")
			response := httptest.NewRecorder()
			router.ServeHTTP(response, request)

			if response.Code != http.StatusAccepted {
				t.Fatalf("expected 202, got %d", response.Code)
			}

			queued := <-queue
			if queued.EventType != tt.expectedEvent {
				t.Fatalf("expected eventType %q, got %q", tt.expectedEvent, queued.EventType)
			}
			if queued.EventType == EventTypeConversation && (queued.TokensUsed == nil || *queued.TokensUsed != 150) {
				t.Fatalf("unexpected conversation tokensUsed: %+v", queued)
			}
		})
	}

	snapshot := stats.Snapshot(len(queue), cap(queue))
	if snapshot.Received != 3 || snapshot.Accepted != 3 || snapshot.ValidationErrors != 0 {
		t.Fatalf("unexpected stats snapshot: %+v", snapshot)
	}
}

func TestDataCollectGatewayReportRejectsUnsupportedEvent(t *testing.T) {
	gin.SetMode(gin.TestMode)

	queue := make(chan *Message, 1)
	stats := NewStats()
	gateway := NewDataCollectGateway(queue, stats)

	router := gin.New()
	router.POST("/report", gateway.Collect)

	request := httptest.NewRequest(http.MethodPost, "/report", strings.NewReader(`{"source":"unknown","userId":"u1","eventType":"click","timestamp":1}`))
	request.Header.Set("Content-Type", "application/json")
	response := httptest.NewRecorder()
	router.ServeHTTP(response, request)

	if response.Code != http.StatusBadRequest {
		t.Fatalf("expected 400, got %d", response.Code)
	}
	if len(queue) != 0 {
		t.Fatalf("expected queue to remain empty, got length %d", len(queue))
	}

	snapshot := stats.Snapshot(len(queue), cap(queue))
	if snapshot.Received != 1 || snapshot.Accepted != 0 || snapshot.ValidationErrors != 1 {
		t.Fatalf("unexpected stats snapshot: %+v", snapshot)
	}
}

func TestDataCollectGatewayTracksValidationAndQueueFull(t *testing.T) {
	gin.SetMode(gin.TestMode)

	queue := make(chan *Message, 1)
	stats := NewStats()
	gateway := NewDataCollectGateway(queue, stats)

	router := gin.New()
	router.POST("/collect", gateway.Collect)

	invalidRequest := httptest.NewRequest(http.MethodPost, "/collect", strings.NewReader(`{"userId":"","eventType":"user_login","timestamp":1}`))
	invalidRequest.Header.Set("Content-Type", "application/json")
	invalidResponse := httptest.NewRecorder()
	router.ServeHTTP(invalidResponse, invalidRequest)

	if invalidResponse.Code != http.StatusBadRequest {
		t.Fatalf("expected 400 for invalid request, got %d", invalidResponse.Code)
	}

	queue <- &Message{UserId: "existing", EventType: EventTypeUserLogin, Timestamp: 1}
	fullRequest := httptest.NewRequest(http.MethodPost, "/collect", strings.NewReader(`{"userId":"u2","eventType":"user_login","timestamp":2}`))
	fullRequest.Header.Set("Content-Type", "application/json")
	fullResponse := httptest.NewRecorder()
	router.ServeHTTP(fullResponse, fullRequest)

	if fullResponse.Code != http.StatusServiceUnavailable {
		t.Fatalf("expected 503 when queue is full, got %d", fullResponse.Code)
	}

	snapshot := stats.Snapshot(len(queue), cap(queue))
	if snapshot.ValidationErrors != 1 || snapshot.QueueFull != 1 || snapshot.Received != 2 {
		t.Fatalf("unexpected stats snapshot: %+v", snapshot)
	}
}
