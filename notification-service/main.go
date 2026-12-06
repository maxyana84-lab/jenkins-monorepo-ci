package main

import (
	"log"
	"net/http"
	"os"
	"time"
)

func main() {
	port := os.Getenv("PORT")
	if port == "" {
		port = "8080"
	}
	srv := &http.Server{
		Addr:              ":" + port,
		Handler:           NewRouter(&Store{}),
		ReadHeaderTimeout: 5 * time.Second,
	}
	log.Printf("notification-service listening on :%s", port)
	log.Fatal(srv.ListenAndServe())
}
