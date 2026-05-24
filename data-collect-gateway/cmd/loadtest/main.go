package main

import (
	"bytes"
	"context"
	"encoding/json"
	"flag"
	"fmt"
	"io"
	"math/rand"
	"net/http"
	"os"
	"sort"
	"strings"
	"sync"
	"time"

	"DataCollectGatewayGo/internal"
)

var eventTypes = []string{
	internal.EventTypeUserRegister,
	internal.EventTypeUserLogin,
	internal.EventTypeConversation,
}

var models = []string{
	"deepseek-v4-flash",
	"deepseek-v4",
	"deepseek-chat",
}

type reportEvent struct {
	Source       string `json:"source"`
	UserID       string `json:"userId"`
	EventType    string `json:"eventType"`
	TokensUsed   int64  `json:"tokensUsed,omitempty"`
	Model        string `json:"model,omitempty"`
	ResponseTime int64  `json:"responseTime,omitempty"`
	Timestamp    int64  `json:"timestamp"`
}

type workerResult struct {
	Requests   int64
	Successes  int64
	Errors     int64
	StatusCode map[int]int64
	Latencies  []time.Duration
}

func main() {
	url := flag.String("url", "http://localhost:18082/report", "target url")
	duration := flag.Duration("duration", 10*time.Second, "test duration")
	concurrency := flag.Int("concurrency", 10, "number of concurrent workers")
	timeout := flag.Duration("timeout", 3*time.Second, "per request timeout")
	payload := flag.String("payload", "", "fixed request body; empty sends random user_register/user_login/conversation events")
	flag.Parse()

	if *duration <= 0 {
		_, _ = fmt.Fprintln(os.Stderr, "duration must be greater than 0")
		os.Exit(1)
	}
	if *concurrency <= 0 {
		_, _ = fmt.Fprintln(os.Stderr, "concurrency must be greater than 0")
		os.Exit(1)
	}
	if *timeout <= 0 {
		_, _ = fmt.Fprintln(os.Stderr, "timeout must be greater than 0")
		os.Exit(1)
	}

	transport := &http.Transport{
		MaxIdleConns:        *concurrency * 2,
		MaxIdleConnsPerHost: *concurrency * 2,
		MaxConnsPerHost:     *concurrency * 2,
		IdleConnTimeout:     90 * time.Second,
	}
	client := &http.Client{
		Transport: transport,
		Timeout:   *timeout,
	}
	defer client.CloseIdleConnections()

	ctx, cancel := context.WithTimeout(context.Background(), *duration)
	defer cancel()

	results := make(chan workerResult, *concurrency)
	var wg sync.WaitGroup
	fixedPayload := []byte(strings.TrimSpace(*payload))

	start := time.Now()
	for i := 0; i < *concurrency; i++ {
		workerID := i
		wg.Add(1)
		go func() {
			defer wg.Done()
			results <- runWorker(ctx, client, *url, fixedPayload, workerID)
		}()
	}

	wg.Wait()
	close(results)
	elapsed := time.Since(start)

	merged := workerResult{StatusCode: make(map[int]int64)}
	for result := range results {
		merged.Requests += result.Requests
		merged.Successes += result.Successes
		merged.Errors += result.Errors
		merged.Latencies = append(merged.Latencies, result.Latencies...)
		for code, count := range result.StatusCode {
			merged.StatusCode[code] += count
		}
	}

	sort.Slice(merged.Latencies, func(i, j int) bool {
		return merged.Latencies[i] < merged.Latencies[j]
	})

	qps := float64(merged.Requests) / elapsed.Seconds()
	successRate := 0.0
	if merged.Requests > 0 {
		successRate = float64(merged.Successes) / float64(merged.Requests) * 100
	}

	fmt.Printf("Target: %s\n", *url)
	if len(fixedPayload) == 0 {
		fmt.Println("Payload mode: random supported events")
	} else {
		fmt.Println("Payload mode: fixed payload")
	}
	fmt.Printf("Duration: %s\n", elapsed.Round(time.Millisecond))
	fmt.Printf("Concurrency: %d\n", *concurrency)
	fmt.Printf("Requests: %d\n", merged.Requests)
	fmt.Printf("Successes (2xx): %d\n", merged.Successes)
	fmt.Printf("Errors: %d\n", merged.Errors)
	fmt.Printf("Success rate: %.2f%%\n", successRate)
	fmt.Printf("Achieved QPS: %.2f\n", qps)
	fmt.Println("Status codes:")
	if len(merged.StatusCode) == 0 {
		fmt.Println("  none")
	} else {
		codes := make([]int, 0, len(merged.StatusCode))
		for code := range merged.StatusCode {
			codes = append(codes, code)
		}
		sort.Ints(codes)
		for _, code := range codes {
			fmt.Printf("  %d: %d\n", code, merged.StatusCode[code])
		}
	}

	if len(merged.Latencies) == 0 {
		fmt.Println("Latency: no successful responses recorded")
		return
	}

	fmt.Println("Latency:")
	fmt.Printf("  avg: %s\n", formatLatency(averageLatency(merged.Latencies)))
	fmt.Printf("  p50: %s\n", formatLatency(percentile(merged.Latencies, 0.50)))
	fmt.Printf("  p95: %s\n", formatLatency(percentile(merged.Latencies, 0.95)))
	fmt.Printf("  p99: %s\n", formatLatency(percentile(merged.Latencies, 0.99)))
	fmt.Printf("  max: %s\n", formatLatency(merged.Latencies[len(merged.Latencies)-1]))
}

func runWorker(ctx context.Context, client *http.Client, url string, fixedPayload []byte, workerID int) workerResult {
	result := workerResult{StatusCode: make(map[int]int64)}
	rng := rand.New(rand.NewSource(time.Now().UnixNano() + int64(workerID)*1_000_003))

	for {
		select {
		case <-ctx.Done():
			return result
		default:
		}

		started := time.Now()
		payload := fixedPayload
		if len(payload) == 0 {
			payload = randomPayload(rng)
		}
		request, err := http.NewRequestWithContext(ctx, http.MethodPost, url, bytes.NewReader(payload))
		if err != nil {
			if ctx.Err() != nil {
				return result
			}
			result.Errors++
			result.Requests++
			continue
		}
		request.Header.Set("Content-Type", "application/json")

		response, err := client.Do(request)
		if err != nil {
			if ctx.Err() != nil {
				return result
			}
			result.Errors++
			result.Requests++
			continue
		}

		_, _ = io.Copy(io.Discard, response.Body)
		_ = response.Body.Close()

		result.Requests++
		result.StatusCode[response.StatusCode]++
		if response.StatusCode >= 200 && response.StatusCode < 300 {
			result.Successes++
			result.Latencies = append(result.Latencies, time.Since(started))
		}
	}
}

func randomPayload(rng *rand.Rand) []byte {
	eventType := eventTypes[rng.Intn(len(eventTypes))]
	event := reportEvent{
		UserID:    fmt.Sprintf("u%d", rng.Intn(100000)+1),
		EventType: eventType,
		Timestamp: time.Now().UnixMilli(),
	}

	if eventType == internal.EventTypeConversation {
		event.Source = "agent-service"
		event.TokensUsed = int64(rng.Intn(2000) + 1)
		event.Model = models[rng.Intn(len(models))]
		event.ResponseTime = int64(rng.Intn(2951) + 50)
	} else {
		event.Source = "user-service"
	}

	payload, _ := json.Marshal(event)
	return payload
}

func averageLatency(latencies []time.Duration) time.Duration {
	var total time.Duration
	for _, latency := range latencies {
		total += latency
	}
	return time.Duration(int64(total) / int64(len(latencies)))
}

func percentile(latencies []time.Duration, ratio float64) time.Duration {
	if len(latencies) == 1 {
		return latencies[0]
	}
	index := int(float64(len(latencies)-1) * ratio)
	return latencies[index]
}

func formatLatency(latency time.Duration) string {
	return fmt.Sprintf("%.3fms", float64(latency)/float64(time.Millisecond))
}
