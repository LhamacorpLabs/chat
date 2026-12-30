# Plan: messaging that can be trusted

- A confirmed message is saved, and reaches every device: live, or on its next sync.
- Every device shows the same order.
- Any backend can stop at any time without losing a confirmed message.
- Notifications follow the same rules as today.

It starts with an empty database. There is no migration and no support for older clients.

## How it works

MongoDB is the truth. MQTT only makes changes arrive sooner, so losing an MQTT message does no harm.

### One counter per chat

Every send, delete and reaction is one transaction: raise `Chat.version` by one, and save the message with
that number. Changes to a chat therefore happen strictly one after another, on any number of backends, and
a number is only visible once its change is saved.

| Message field | Meaning |
|---|---|
| `id` | UUID made by the sending device. A retry reuses it, so nothing is posted twice. |
| `seq` | The number it was sent with. Sets the display order and never changes. |
| `version` | The number of its latest change. |
| `reactions` | `[{ userId, type }]`, stored in the message |

After the transaction, the backend publishes the full message to MQTT without waiting for the broker. A new
message also updates `lastMessageAt` (inside the transaction) and schedules the push.

Sending an `id` that is already saved returns the saved message, without a second publish or push. If it
belongs to another user or chat, the answer is 409.

### API

| Request | Answer |
|---|---|
| `GET /api/chats` | As today, plus each chat's `version` |
| `GET .../messages?before=<seq>` | A page of messages, `hasMore`, the chat's `version` |
| `GET .../messages/changes?after=<version>` | Up to 200 changed messages, `hasMore`, the chat's `version` |

The chat's `version` is read before the messages, so a client can't skip a change.

### Client

One `ChatSync` object per open chat. It holds the messages and a `position`: the version it is complete up to.

- Anything that arrives is merged by `id`, the highest `version` wins, and the list is sorted by `seq`.
- A live change numbered `position + 1` moves `position` up. A higher one means something was missed: sync.
- **Sync** asks for the changes after `position`, and moves `position` only if that worked.
- It syncs when the broker confirms the subscription, on focus, and when the 10-second chat list refresh
  shows a higher `version`.
- If there are more than 200 changes, it starts again from the newest page.
- Changes to messages older than the loaded ones are ignored; they come when scrolling up.
- Switching chats throws the object away, along with any late answers.

The chat list refresh is the safety net, so it must never give up: it keeps trying until the user signs out.

## Notifications

Mute, hidden previews, "already read" and "active on another device" stay as they are. Their data is in
MongoDB, so they work with any number of backends.

- Only a new message from someone else notifies, once. Deletes, reactions and repeats never do.
- A chat is marked as read up to the newest message the device really has, and only when it was seen.

## Work

### Backend

- [ ] `MongoConfig`: new database name, so the app starts empty and the old data stays untouched. Transactions
      with automatic retry. Refuse to start, with a clear error, if MongoDB isn't a replica set.
- [ ] `Chat`, `Message` and their responses: the fields above.
- [ ] `MessageService`: send, delete, react, page and `changes`.
- [ ] `MongoIndexes`: `{chatId, seq}` (unique) and `{chatId, version}` instead of the current message indexes.
- [ ] `MessageDecryptionService`: cache by `id` + `version`, so no backend shows a deleted message.
- [ ] `MqttConfig`, `MqttPublisherService`: start without the broker, keep trying to connect, never hold up a
      send, and allow more than the default 10 unconfirmed publishes.
- [ ] Remove the `reacts` collection and its classes and endpoints, the chat metadata endpoint, timestamp
      cursors and `ImageMigration`.

### Frontend

- [ ] `lib/chatSync.ts`: `ChatSync`, replacing `lib/messages.ts`.
- [ ] Chat page: use it, and remove the loading, catch-up and reaction polling code.
- [ ] Send: reuse the `id` and uploaded images when retrying. Show the message from the server's answer.
- [ ] `mqtt.ts`: `resubscribe: false`, so the subscribed callback waits for the broker. Stay subscribed when
      refreshing the login fails for lack of network.
- [ ] `metadataPolling.ts`: keep going when refreshing the login fails for lack of network.

### Tests

- [ ] Backend, on a real MongoDB: two instances sending at once, repeated `id`s, a delete and a reaction at the
      same time, and sending while the broker is down.
- [ ] `ChatSync`: late, repeated and missed changes, failed syncs, switching chats, notifications.
- [ ] In a browser, with two backends: offline device, slow broker, a backend killed while sending, broker
      stopped, waking up offline with an expired login, push with the app closed.

The backend's MongoDB tests are skipped when Docker isn't running, so check that they really ran.

## Hosting

- **MongoDB as a replica set.** One member is enough to run; three to survive losing a server.
- **Two or more backends behind a load balancer**, without sticky sessions. The broker's login checks go
  through it too.
- **One broker is enough.** While it is down, focused windows update about every 10 seconds.
- **30 seconds for a backend to stop**, so it can send the pushes it is holding. One that crashes loses those
  pushes (up to 10 seconds' worth), never the messages.
