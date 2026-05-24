package internal

import (
	"context"
	"encoding/json"

	"github.com/segmentio/kafka-go"
)

type Producer interface {
	SendBatch(ctx context.Context, messages []*Message) error
	Close() error
}

type KafkaProducer struct {
	writer *kafka.Writer
}

func NewKafkaProducer(brokers []string, topic string) *KafkaProducer {
	return &KafkaProducer{
		writer: &kafka.Writer{
			Addr:         kafka.TCP(brokers...),
			Topic:        topic,
			Balancer:     &kafka.Hash{},
			Compression:  kafka.Snappy,
			RequiredAcks: kafka.RequireAll,
		},
	}
}

func (p *KafkaProducer) SendBatch(ctx context.Context, messages []*Message) error {
	kafkaMessages := make([]kafka.Message, 0, len(messages))
	for _, message := range messages {
		value, err := json.Marshal(message)
		if err != nil {
			return err
		}

		kafkaMessages = append(kafkaMessages, kafka.Message{
			Key:   []byte(message.UserId),
			Value: value,
		})
	}

	return p.writer.WriteMessages(ctx, kafkaMessages...)
}

func (p *KafkaProducer) Close() error {
	return p.writer.Close()
}
