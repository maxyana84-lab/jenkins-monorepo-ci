package main

import (
	"encoding/json"
	"errors"
	"net/http"
	"strings"
	"sync"
)

// Notification is a message to be delivered to a user over a channel.
type Notification struct {
	ID      int    `json:"id"`
	UserID  int    `json:"user_id"`
	Channel string `json:"channel"`
	Message string `json:"message"`
}

var allowedChannels = map[string]bool{"email": true, "sms": true, "push": true}

// Validate checks that a notification can be sent.
func (n Notification) Validate() error {
	if n.UserID <= 0 {
		return errors.New("user_id must be positive")
	}
	if !allowedChannels[strings.ToLower(n.Channel)] {
		return errors.New("channel must be one of email, sms, push")
	}
	if strings.TrimSpace(n.Message) == "" {
		return errors.New("message is required")
	}
	return nil
}

// Store keeps notifications in memory.
type Store struct {
	mu     sync.Mutex
	nextID int
	items  []Notification
}

// Add saves a notification and assigns it an ID.
func (s *Store) Add(n Notification) Notification {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.nextID++
	n.ID = s.nextID
	s.items = append(s.items, n)
	return n
}

// List returns a copy of all notifications.
func (s *Store) List() []Notification {
	s.mu.Lock()
	defer s.mu.Unlock()
	return append([]Notification(nil), s.items...)
}

// NewRouter wires the HTTP handlers.
func NewRouter(store *Store) http.Handler {
	mux := http.NewServeMux()
	mux.HandleFunc("GET /health", func(w http.ResponseWriter, _ *http.Request) {
		writeJSON(w, http.StatusOK, map[string]string{"status": "ok", "service": "notification-service"})
	})
	mux.HandleFunc("GET /notifications", func(w http.ResponseWriter, _ *http.Request) {
		writeJSON(w, http.StatusOK, store.List())
	})
	mux.HandleFunc("POST /notifications", func(w http.ResponseWriter, r *http.Request) {
		var n Notification
		if err := json.NewDecoder(r.Body).Decode(&n); err != nil {
			writeJSON(w, http.StatusBadRequest, map[string]string{"error": "invalid JSON"})
			return
		}
		if err := n.Validate(); err != nil {
			writeJSON(w, http.StatusBadRequest, map[string]string{"error": err.Error()})
			return
		}
		writeJSON(w, http.StatusCreated, store.Add(n))
	})
	return mux
}

func writeJSON(w http.ResponseWriter, status int, v any) {
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(v)
}
