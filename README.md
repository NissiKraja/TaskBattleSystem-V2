# Distributed Task Battle System

A timed quiz battle between players on different laptops, with a graphical interface (Java **Swing**). Four independent Java services talk over the network with **Socket/ServerSocket** and **Java RMI**.

> The console-only version of these instructions (no GUI) is in [README-console.md](README-console.md). The console `Server.java` and `Client.java` still work, and console players can play in the same game as GUI players.

## Architecture

```
 Laptop 2                         Laptop 1                         Laptop 3 (and more)
+----------------+   socket   +-------------------------+  socket  +--------------------+
|  Task Service  | ---------> |  Coordinator / Gateway  | <------> |  Player            |
|  (creates      |  TASK,     |  port 5000              |  TASK,   |  ClientGUI (Swing) |
|   challenges)  |  ROUND_END |  thread per connection, |  ANSWER, |  or Client         |
+----------------+            |  routes messages,       |  RESULT, |  (console)         |
        |                     |  numbers players P1..,  |  FEED,   +--------------------+
        |                     |  detects disconnects    |  PLAYER_LIST
        | RMI                 +-------------------------+
        | registerTask()                  | RMI submitAnswer(), getScoreboard()
        v                                 v
+-----------------------------------------------------------+
|  Score Service (RMI registry 1099, RMI object 1100)       |
|  validates answers, gives points, keeps the scoreboard,   |
|  saves it to scoreboard.txt                               |
+-----------------------------------------------------------+
```

The correct answer goes **only** from the Task Service to the Score Service (RMI). Players never receive it, and the Score Service refuses to reveal it until the task's time is over. The live feed only says *who* answered and whether they were right, never the answer itself.

| Service | Package | Network | Threads |
|---|---|---|---|
| Score Service | `score` | RMI server (registry on 1099, object on 1100) | RMI runs every call on its own thread; `ConcurrentHashMap` + `synchronized` keep data safe |
| Gateway | `gateway` | `ServerSocket` on 5000, RMI client | one thread per connection from a cached thread pool, plus a heartbeat thread per connection |
| Task Service | `task` | `Socket` to Gateway, RMI client | main thread runs the game, a listener thread reads Gateway messages |
| Player (GUI) | `gui` | `Socket` to Gateway | listener thread passes messages to the Swing Event Dispatch Thread, a sender thread sends answers, a pool of 4 threads times the open tasks, Swing `Timer`s run the animations |
| Player (console) | `solver` | `Socket` to Gateway | listener thread, keyboard thread, a pool of 4 threads that runs a countdown for every open task |
| shared | `common` | `Message`, `Task`, `ScoreRemote` (RMI interface), `Connection` (Object streams) | |

Messages are `Message` objects sent with `ObjectOutputStream`/`ObjectInputStream` (like the AES-Server and Serializimi exercises).

### Message types

| Type | Direction | Meaning |
|---|---|---|
| `REGISTER` / `REGISTERED` | service/player -> Gateway -> back | join; the reply says which number you got (`You are P2`) |
| `TASK` | Task Service -> Gateway -> players | a new task (without the answer) |
| `ANSWER` / `RESULT` | player -> Gateway (-> Score Service via RMI) -> player | an answer and whether it was correct |
| `FEED` | Gateway -> all players | live event: `Ana answered task #3: CORRECT +15 (first!)` |
| `PLAYER_LIST` | Gateway -> all players | `Players: P1 Ana, P2 Bob` after every join or leave |
| `ROUND_END` / `GAME_OVER` | Task Service -> Gateway -> players | correct answer, scoreboard, winner |
| `GAME_START`, `INFO`, `ERROR`, `SCOREBOARD` | | game start, lobby countdown, join/leave, errors |

### GUI files

| File | What it does |
|---|---|
| `ServerGUI.java` | Server window: starts the 3 services as separate processes, shows the IP to join with, service status lights, players with live scores and a colored log |
| `ClientGUI.java` | Starts the player window |
| `gui/ClientWindow.java` | Player window: join screen -> game screen |
| `gui/JoinPanel.java` | Server IP + name form |
| `gui/GamePanel.java` | Game screen; turns server messages into animations |
| `gui/StagePanel.java` | Lobby, question card with countdown ring, round results, winner podium |
| `gui/ScoreboardPanel.java` | Animated scoreboard (rows move when ranks change) |
| `gui/FeedPanel.java` | Live feed of what everyone does |
| `gui/EffectsLayer.java` | Flashes, flying "+15", banners, toasts, confetti |
| `gui/GameClient.java` | Network part of the GUI player |
| `gui/Theme.java`, `gui/Widgets.java` | Colors, fonts, player avatars, styled buttons and fields |

## Game rules

* Each round the Task Service sends **two tasks that are open at the same time** (the second arrives 4 seconds after the first). Each has its own countdown. A task has an **ID, type, content, points and time limit**.
* Correct answer in time = task points, **+5 bonus** for the first correct answer. Wrong or late = 0. One answer per task.
* After each round everyone sees the correct answer and the scoreboard. At the end the winner is announced.
* Task types: REVERSE (decode a secret message), PALINDROME, PRIME, SORT, WORD_COUNT, ARITHMETIC (network word problems), TRIVIA (Java and networking).
* **Random questions:** 51 fixed questions plus 15 new random ones generated every game (random primes, numbers to sort, arithmetic, palindrome codes, word counts, reversed messages). The order is shuffled, there are no repeats in a game, and two questions of the same type never come one after another. Add your own in `task/TaskFactory.java`.

## Players: P1, P2, P3 ...

When a player joins, the Gateway gives them the smallest free number. Each number has its own color, the same on every screen:

| P1 | P2 | P3 | P4 | P5 | P6 | P7 | P8 |
|---|---|---|---|---|---|---|---|
| pink | blue | green | amber | purple | teal | orange | lime |

A player keeps the number until they leave.

## How to run (VS Code)

Open the **TaskBattleSystem** folder itself in VS Code (File > Open Folder), not the parent folder. Nothing extra needs to be installed: Swing is part of the JDK.

1. Open `src/ServerGUI.java` and click **Run** above `main`. Choose the number of rounds with **-** / **+** and press **START SERVER**. The three services start as separate processes, their status lights turn green, and the window shows the IP players should use.
2. Open `src/ClientGUI.java` and click **Run**. Keep `localhost` if the server is on the same computer, otherwise type the IP shown in the server window. Type your name and press **JOIN THE BATTLE**.
3. Run `ClientGUI.java` again for each extra player (or run it on other laptops).

The game starts by itself 15 seconds after the first player joins, and a new game starts after each one ends.

### What the player sees

* **Lobby:** a countdown to the start and the avatars of everyone in the arena.
* **Question card:** colored by task type, with a countdown ring that goes green -> yellow -> red and pulses in the last 5 seconds.
  * Yes/no questions (palindrome, prime): big **YES** / **NO** buttons, or press **Y** / **N**.
  * Other questions: type the answer and press **Enter** (or **SEND**).
* **Two open tasks:** a button for each one shows its time left. Click to switch; what you typed is kept. After an answer the game moves to the other open task by itself.
* **Who has answered:** every player's avatar, faded until they answer, then marked with a gold star (first), a green check (correct), a red X (wrong) or a clock (too late).
* **Effects:** a green flash and a flying "+15" for a correct answer, a red flash and a shake for a wrong one, a "ROUND 2" banner for each new round, and toasts like "P2 Bob answered first!".
* **Right side:** an animated scoreboard (scores count up, rows move when ranks change, a crown for the leader) and a live feed.
* **Round results:** for both tasks, the correct answer, your result, and who got it right.
* **Game over:** the winner with a crown, a podium for the top 3, and confetti.

### Command-line arguments (optional)

* `ServerGUI [rounds]`, for example `ServerGUI 8`
* `ClientGUI [server IP] [name]` fills in the join form

### Running each service on its own (for the multi-laptop demo)

Every service still has its own `main`, so they are truly independent:

| Service | Main class | Arguments |
|---|---|---|
| Score Service | `score.ScoreService` | `[this laptop IP]` |
| Gateway | `gateway.GatewayService` | `[Score Service IP]` |
| Task Service | `task.TaskService` | `[Gateway IP] [Score IP] [rounds]`, then type `start` |
| Player (GUI) | `ClientGUI` | `[Gateway IP] [name]` |
| Player (console) | `Client` or `solver.SolverService` | `[Gateway IP] [name]` |

`ServerGUI.java` (and `Server.java`) start the first three for you, each as its **own Java process** (the log shows the PIDs), and show their logs in one window. They still talk to each other only through the network (socket on port 5000 and RMI on ports 1099 and 1100), never by calling each other's code. The server window only reads their log output.

## If it doesn't connect

* Allow Java in **Windows Firewall** (the pop-up on first run, choose Private networks), or open TCP ports 5000, 1099 and 1100.
* Players on other laptops must type the IP shown in the server window, and be on the same Wi-Fi.
* If you run the Score Service alone on another laptop, pass that laptop's own IP as its argument. Without it RMI may tell the others to connect to `127.0.0.1`.
* "Port 1099 (RMI) is already in use" means another RMI program (or an old Server) is still running. Stop it and press START SERVER again.
* Some university Wi-Fi networks block laptop-to-laptop traffic. A phone hotspot works.

## Error handling to show in the demo

* **Close a player window mid-game:** the Gateway logs the disconnect and removes the player. The others see "Bob left the battle", the player disappears from their scoreboard, and the game continues.
* **Turn off Wi-Fi on a player's laptop:** both sides send a PING every 5 seconds. After 15 seconds of silence the Gateway logs `No signal from 'Bob' for 15s` and removes the player. Bob can join again with the same name and gets his points back.
* **Join with a name that is taken:** the join screen shakes and shows `The name 'Nisi' is already taken.` Pick another name and try again.
* **Answer after the timer:** the answer box locks and shows `Time's up!`. The server also rejects late or duplicate answers itself (`Too late!`, `You already answered`).
* **Type a wrong IP:** the join screen says `Can't reach the server at ...` instead of crashing.
* **Stop the server:** players see a **Disconnected** screen with a button to go back to the join screen.
* **Running the services separately:** stop the Score Service and players get the error `Score Service is offline. Answer not counted.`. Stop the Task Service and players get `Task Service disconnected. Game paused.`. Both appear as red toasts and in the live feed.
* **Restart the Score Service during a game:** it loads `scoreboard.txt`, the Gateway and the Task Service reconnect to it, and the game continues with the same points. Answers sent while it is down, and the tasks open at that moment, are lost.

## Known limits

* Every laptop must run this same version of the code (the older version doesn't send PING messages and gets disconnected).
* There is no login: the RMI methods can be called by any program on the same network. Use a trusted network.
* A player who joins in the middle of a round starts with the next round.

## Documents

The project report, the presentation, the architecture diagram and the test screenshots are in `docs/`.
