# MailLite - Minimal Mail System

A simple yet complete email-like system built from scratch using Java sockets. It uses TCP for reliable message delivery and UDP for real-time new-mail notifications. Designed as a client-server application with persistent storage, user presence, and a modern Swing GUI.

**Course:** Networks1 (10636454)  
**Institution:** An-Najah National University  
**Instructor:** Dr. Eng. Saed TARAPIAH  
**Academic Year:** 2025-2026

## Motivation

This project was developed as the final assignment for the Networks1 course to demonstrate practical understanding of socket programming, custom application-level protocol design, concurrent server handling, persistent connections, and real-time notifications using TCP and UDP in Java.

## Build Status

✅ Fully functional and tested on Windows, macOS, and Linux.

⚠️ **Known limitation:** Auto-cleanup of archived messages is set to 2 minutes by default (intended for demo/testing). Change the cleanup value in the server GUI for production-like use.

## Code Style

Standard Java naming conventions and structure. Code is split logically between server and client with clear separation of networking, GUI, and storage concerns.

## Screenshots

- **Server GUI:** Real-time user monitoring, user management, configuration, and logs.
- **Client GUI:** Inbox/Sent/Archive tabs, compose panel, online users list with status, search, activity log, and instant UDP notifications.

## Tech/Framework Used

- Java SE 8+
- Java Swing (GUI)
- Java Sockets (TCP & UDP)
- Plain file-based persistence (no external database)

## Features

- Full inbox, sent, and archive folders with soft-delete & restore
- Multi-recipient message sending
- Real-time online user presence (Active/Busy/Away) with auto-away
- Instant UDP new-mail notifications
- Message search by sender/subject
- Color-coded messages and export of conversation history
- Server-side user management GUI
- Configurable archived message retention
- Comprehensive client and server logging

## Code Examples
```java
// Simple client connection (excerpt)
output.println("HELO " + username + " UDP:" + udpPort);
output.println("AUTH " + username + " " + password);
```
```java
// Server handling a new client (simplified)
new Thread(() -> handleClient(socket, udpPortFromClient)).start();
```

## Installation
```bash
# Download the two files
# MailLiteServer.java
# MailLiteClient.java

# Compile
javac MailLiteServer.java
javac MailLiteClient.java

# Run server
java MailLiteServer

# Run client(s)
java MailLiteClient
```

## API Reference

Custom text-based protocol over TCP (similar to SMTP/POP3).

**Commands:** `HELO`, `AUTH`, `SETSTAT`, `WHO`, `LIST`, `RETR`, `SEND`, `DELE`, `RESTORE`, `STAT`, `QUIT`

**UDP notification format:** `NOTIFY NEWMAIL <user> <unread_count>`

Full protocol specification is included in the original detailed documentation.

## Tests

- Manual testing with multiple simultaneous clients
- Default users created automatically: `alice/pass123`, `bob/pass456`, `carol/pass789`, `dave/pass000`
- Automated cleanup testing (2-minute default)
- UDP notification verification across different machines

## How to Use?

1. Start the server (`java MailLiteServer`) and click "Start Server"
2. Launch one or more clients (`java MailLiteClient`)
3. Login with any default user or create new ones from the server GUI
4. Send messages, change status, archive/restore, search, export history
5. Observe real-time online list and instant new-mail popups

**For LAN/Internet use:** Enter the server's IP address instead of localhost (port forwarding required for public internet access).

## Contribute

Feel free to fork and submit pull requests. Suggested improvements:

- Switch file storage to SQLite
- Add message attachments
- Implement end-to-end encryption
- Replace Swing with JavaFX for a more modern look

## Credits

- **Developed by:** [Ahmed Saif] & [Baker Mialeh]
- **Course Instructor:** Dr. Eng. Saed TARAPIAH
- Inspired by classic SMTP/POP3 protocols and Java socket tutorials

## License

Educational project for academic use at An-Najah National University - 2025/2026. Free to use, modify, and distribute for non-commercial and educational purposes.
