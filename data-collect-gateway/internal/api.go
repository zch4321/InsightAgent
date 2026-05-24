package internal

import (
	"log/slog"
	"net/http"

	"github.com/gin-gonic/gin"
)

type DataCollectGateway struct {
	Queue chan<- *Message
	Stats *Stats
}

func NewDataCollectGateway(q chan<- *Message, stats *Stats) *DataCollectGateway {
	return &DataCollectGateway{
		Queue: q,
		Stats: stats,
	}
}

func (d *DataCollectGateway) Collect(c *gin.Context) {
	if d.Stats != nil {
		d.Stats.RecordReceived()
	}

	var msg Message
	if err := c.ShouldBindJSON(&msg); err != nil {
		if d.Stats != nil {
			d.Stats.RecordBindError()
		}
		slog.Warn("One Message failed to bind JSON", "error", err)
		c.JSON(http.StatusBadRequest, gin.H{"error": "invalid json"})
		return
	}
	if err := msg.CleanAndValidate(); err != nil {
		if d.Stats != nil {
			d.Stats.RecordValidationError()
		}
		slog.Warn("One Message failed validation", "error", err)
		c.JSON(http.StatusBadRequest, gin.H{"error": err.Error()})
		return
	}

	select {
	case d.Queue <- &msg:
		if d.Stats != nil {
			d.Stats.RecordAccepted()
		}
		c.JSON(http.StatusAccepted, gin.H{"status": "accepted"})
	default:
		if d.Stats != nil {
			d.Stats.RecordQueueFull()
		}
		slog.Error("Message queue is full")
		c.JSON(http.StatusServiceUnavailable, gin.H{"error": "message queue is full"})
	}
}

func (d *DataCollectGateway) Health(c *gin.Context) {
	c.JSON(http.StatusOK, gin.H{
		"status":        "ok",
		"queueLength":   len(d.Queue),
		"queueCapacity": cap(d.Queue),
	})
}

func (d *DataCollectGateway) StatsHandler(c *gin.Context) {
	if d.Stats == nil {
		c.JSON(http.StatusOK, StatsSnapshot{
			QueueLength:   len(d.Queue),
			QueueCapacity: cap(d.Queue),
		})
		return
	}

	c.JSON(http.StatusOK, d.Stats.Snapshot(len(d.Queue), cap(d.Queue)))
}
