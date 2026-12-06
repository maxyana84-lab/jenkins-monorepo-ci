package main

import (
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
)

func TestValidate(t *testing.T) {
	cases := []struct {
		name    string
		n       Notification
		wantErr bool
	}{
		{"valid email", Notification{UserID: 1, Channel: "email", Message: "hi"}, false},
		{"bad user", Notification{UserID: 0, Channel: "sms", Message: "hi"}, true},
		{"bad channel", Notification{UserID: 1, Channel: "fax", Message: "hi"}, true},
		{"empty message", Notification{UserID: 1, Channel: "push", Message: "  "}, true},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			if err := tc.n.Validate(); (err != nil) != tc.wantErr {
				t.Fatalf("Validate() error = %v, wantErr %v", err, tc.wantErr)
			}
		})
	}
}

func TestHealth(t *testing.T) {
	rec := httptest.NewRecorder()
	NewRouter(&Store{}).ServeHTTP(rec, httptest.NewRequest(http.MethodGet, "/health", nil))
	if rec.Code != http.StatusOK {
		t.Fatalf("status = %d", rec.Code)
	}
}

func TestCreateAndList(t *testing.T) {
	router := NewRouter(&Store{})
	body := `{"user_id": 5, "channel": "email", "message": "Welcome"}`
	rec := httptest.NewRecorder()
	router.ServeHTTP(rec, httptest.NewRequest(http.MethodPost, "/notifications", strings.NewReader(body)))
	if rec.Code != http.StatusCreated {
		t.Fatalf("create status = %d, body = %s", rec.Code, rec.Body)
	}
	rec = httptest.NewRecorder()
	router.ServeHTTP(rec, httptest.NewRequest(http.MethodGet, "/notifications", nil))
	if !strings.Contains(rec.Body.String(), "Welcome") {
		t.Fatalf("list body = %s", rec.Body)
	}
}

func TestCreateRejectsBadInput(t *testing.T) {
	router := NewRouter(&Store{})
	for _, body := range []string{"not json", `{"user_id": 1, "channel": "fax", "message": "x"}`} {
		rec := httptest.NewRecorder()
		router.ServeHTTP(rec, httptest.NewRequest(http.MethodPost, "/notifications", strings.NewReader(body)))
		if rec.Code != http.StatusBadRequest {
			t.Fatalf("body %q: status = %d", body, rec.Code)
		}
	}
}
