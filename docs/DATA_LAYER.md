# The phone link (Stage 3)

RBSB-Weather for Galaxy Watch. Created By Shane BlackbuRn

How the watch receives the weather from RBSB-Weather for Android over Google Play services' Wearable Data Layer. The payloads and their checks are the Stage 1 sync format (`docs/SYNC_FORMAT.md`, unchanged). The phone side is Android 0.8.0 (Stage 6); until then the watch side is tested on its own.

## What crosses the link

| Path | Kind | Direction | Carried as |
|---|---|---|---|
| `/rbsb/v1/snapshot` | data item (urgent) | phone → watch | the item's data bytes: the gzip JSON snapshot |
| `/rbsb/v1/settings` | data item | phone → watch | the item's data bytes: the gzip JSON settings |
| `/rbsb/v1/refresh` | message | watch → phone | the gzip JSON refresh request |
| `rbsb_watch`, `rbsb_watch_v1` | capability | declared by the watch (`res/values/wear.xml`) | |
| `rbsb_phone_v1` | capability | looked for on the phone | |

Play services only connects apps with the **same package name and signing**:
- `.dev` debug builds with the shared debug key;
- release builds with the production key (signing gate 2, Stage 8).

## Receiving

1. **`RbsbListenerService`** (`datalayer/`) is started by Play services for changed items under `wear://*/rbsb/v1/` only (the manifest's intent filter), even when the app is closed.
2. **`Inbox`** handles every delivery:
   - paths not starting `/rbsb/` are ignored, as is any unknown path;
   - snapshot and settings go to `WeatherStore`, which checks them with the Stage 1 codecs (size, schema, ranges, 16 rejection reasons) and ordering rules.
3. **Saving:** a valid, newer snapshot is written in full and then swapped in. An open app redraws at once.
4. **Dropping:** anything invalid, older or a repeat is dropped and the cached copy kept.
5. **Logging:** only the path and the outcome or rejection reason are logged (tag `RBSBSync`), never the weather or the place.
6. **When the app comes to the front** (`MainActivity.onStart`), `PhoneLink.onAppStarted`:
   - reads the items already stored on the watch through the same Inbox (this covers a watch app installed after the phone last published);
   - checks the phone;
   - asks for fresh weather if due.

## The phone's status

- **Not connected:** no connected node.
- **Phone app update needed:** a phone, but nothing answering to `rbsb_phone_v1`.
- **Connected:** the phone app is reachable.

The status is shown on the no-data screens (with **Try again**) and in About. Every Play services call has a 10-second limit, so a slow or missing Play services never holds the app up.

## Asking for fresh weather (decision D4)

**When it asks:**
- the app is opened with no data, or data over 45 minutes old;
- at most once every 10 minutes.

**How the limit works:**
- The time of the last request is kept in a small file (`files/weather/last-refresh-request`), so closing and reopening the app can't get round the limit.
- A damaged file, or a clock moved back, never blocks requests for good.

**What is sent:** the message carries `sentAt` and the `fetchedAt` the watch already has, sent to the nearest phone with `rbsb_phone_v1`.

## Safeguards (checked in CI, `scripts/check-manifest.py`)

- **No permissions requested** apart from the one AndroidX adds for itself (`…DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`).
- **Exported components, and nothing else:**
  - the launcher activity;
  - the listener, which must take only `DATA_CHANGED` for `wear://*/rbsb/v1/`;
  - AndroidX's profile installer, which only the system shell (DUMP) can reach.
- **Both APKs:** the debug and release APKs are both checked.

## Tests

- **Unit (`InboxTest`):**
  - every Stage 1 sample through the receive path with its expected result;
  - ordering: newer, duplicate, older, a reinstalled phone, future-dated;
  - other paths ignored;
  - settings applied;
  - the log never carries the weather or the place.
- **Unit (`RefreshLimiterTest`):**
  - an hour of app opens and closes sends at most one request every 10 minutes, across restarts;
  - fresh data is never requested;
  - a damaged file or a clock moved back doesn't block requests.
- **On every emulator (`DataLayerDeviceTest`, real Play services):**
  - **Listener delivery:** whether an item written on the same device reaches the listener, measured and reported.
  - **Start-up read:** the stored item is read through the Inbox into the cache.
  - **Checks through the real Data Layer:** a newer item is saved, a future-dated one refused, settings applied, other paths ignored.
  - **Start-up check:** with no phone paired, it reports not connected.

## Not tested until later stages

- **Live delivery from a real phone:** Stage 6 (Android 0.8.0) and signing gate 2 (Stage 8, real paired devices).
- **Delivery while the app isn't running:** the system starts the listener for a changed item. That needs a second device to write the item, so it is tested at Stage 6.
- **Force-stopped app:** after the app has been force-stopped, Android delivers nothing until it is opened again (Android's stopped state). Opening the app then reads the stored items.
