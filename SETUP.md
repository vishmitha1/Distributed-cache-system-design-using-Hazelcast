# Setup guide: from clone to a running cluster

This guide takes you from an empty machine to the app running on every laptop.
Do the steps in order. Each step ends with a check, so you know it worked before you move on.

The examples use three laptops:

| Laptop | Node name | IP address |
|---|---|---|
| Laptop 1 | `LAPTOP-1` | `192.168.1.10` |
| Laptop 2 | `LAPTOP-2` | `192.168.1.11` |
| Laptop 3 | `LAPTOP-3` | `192.168.1.12` |

You can use two laptops or more than three. Keep the pattern: one node name and one fixed IP per laptop.

---

## Part 0: What you need

- **One build PC with internet.** This can be one of the laptops. It downloads the libraries and builds the app once.
- **2 or 3 laptops** running Windows 10/11 (Linux works too; the commands are given where they differ).
- **An Ethernet port on every laptop.** Use a USB-to-Ethernet adapter if a laptop has none.
- **A network switch** (any simple unmanaged switch) **or a router with LAN ports**, and one network cable per laptop.
  Wi-Fi works too, with no code changes: follow [Part C-W](#part-c-w-network-over-wi-fi-instead-of-cable) instead of Part C.
- **A USB stick or shared folder**, to copy the app to the laptops.

The laptops don't need internet. Only the build PC does.

---

## Part A: The build PC (do once)

### A1. Install Java 21 (JDK)
1. Download and install **JDK 21**, for example Eclipse Temurin 21 from adoptium.net or Oracle JDK 21.
   Tick **"Set JAVA_HOME"** and **"Add to PATH"** if the installer offers them.
2. Open a **new** terminal and check:
   ```
   java -version
   ```
   ✅ It shows `21.x`. If it shows an older version, another Java comes first in PATH. Fix PATH and open a new terminal.

### A2. Install Maven
1. Download **Apache Maven 3.9+** (the binary zip) from maven.apache.org and unzip it, for example to `C:\tools\apache-maven-3.9.8`.
2. Add `C:\tools\apache-maven-3.9.8\bin` to the **PATH** environment variable.
   (Windows: Start → "Edit the system environment variables" → Environment Variables → Path → Edit → New.)
3. Open a **new** terminal and check:
   ```
   mvn -version
   ```
   ✅ It shows Maven 3.9.x and **Java version: 21**.

### A3. Install Git and clone the code
1. Install **Git for Windows** from git-scm.com.
2. Clone the repository and go into it:
   ```
   git clone https://github.com/vishmitha1/Distributed-cache-system-design-using-Hazelcast.git
   cd Distributed-cache-system-design-using-Hazelcast
   ```
   ✅ The folder contains `pom.xml`, `src`, `README.md` and `SETUP.md`.

### A4. Build the app
```
mvn clean package
```
- The first build downloads all libraries, so it needs internet and takes a few minutes.
- It runs all tests. The tests start Hazelcast members on ports **5911–5913** and **5931**, so keep those free.
- Lines like `Could not connect to: /127.0.0.1:5912` during the tests are normal: test members try each other while starting.

✅ The build ends with `Tests run: 51, Failures: 0` and `BUILD SUCCESS`, and the file `target\app.jar` exists (about 77 MB).

> If the build fails with `Failed to delete target\app.jar`, the app is still running from that file. Stop it and build again.

### A5. (Optional) Open the code in IntelliJ IDEA
1. **File → Open** → select the project folder → **Open as Project**. If asked, choose **Maven**.
2. **File → Project Structure → Project → SDK**: select JDK 21.
3. Install the **Lombok** plugin if IntelliJ asks, and accept **Enable annotation processing**.
4. If the Maven tool window doesn't list the project, right-click `pom.xml` → **Add as Maven Project**.

✅ No red imports. The warning `Driver class org.h2.Driver not found` in `application.yml` disappears after the Maven reload.

### A6. Prepare one folder per laptop
On the build PC, create this folder three times, once per laptop:

```
token-app-LAPTOP-1\
    app.jar            ← copy of target\app.jar (the SAME file for every laptop)
    application.yml    ← this laptop's settings (see below)
    start.bat          ← starts the app (see below)
```

**`application.yml`** (only `node-name` changes per laptop):
```yaml
app:
  node-name: LAPTOP-1
  cluster:
    name: TOKEN-TEST
    port: 5801
    interface: 192.168.1.*
    members: 192.168.1.10,192.168.1.11,192.168.1.12
    backup-count: 1
    min-members: 2
    heartbeat-timeout-seconds: 15
server:
  port: 8080
```
Spring Boot reads an `application.yml` placed **next to the jar**, and its values override the copy built into the jar.
This way you never need to rebuild to change a laptop's settings.

**`start.bat`** (the same file for every laptop):
```bat
@echo off
cd /d "%~dp0"
java --add-modules java.se --add-exports java.base/jdk.internal.ref=ALL-UNNAMED --add-opens java.base/java.lang=ALL-UNNAMED --add-opens java.base/sun.nio.ch=ALL-UNNAMED --add-opens java.management/sun.management=ALL-UNNAMED --add-opens jdk.management/com.sun.management.internal=ALL-UNNAMED -jar app.jar
pause
```
`cd /d "%~dp0"` makes the folder of `start.bat` the working folder, so the app finds `application.yml`
and creates its database in `data\` there. `pause` keeps the window open if the app stops, so you can read the error.
The JVM flags are explained in [Reference: JVM flags](#reference-jvm-flags).

**Why every laptop needs the same `app.jar`:** laptops send tokens and processors to each other as serialised Java objects.
Laptops running different builds can fail to read each other's data.

✅ Three folders, each with the same `app.jar`, its own `node-name`, and `start.bat`.

---

## Part B: Each laptop

Do B1–B3 on **every** laptop.

### B1. Install Java 21
The laptops have no internet, so copy the JDK 21 installer from the build PC on the USB stick and install it.
A JRE 21 is enough, but the JDK is fine too. Maven and Git are **not** needed on the laptops.

✅ `java -version` shows `21.x` in a new terminal.

### B2. Copy the app folder
Copy `token-app-LAPTOP-1` to laptop 1 (for example to `C:\token-app`), `token-app-LAPTOP-2` to laptop 2, and so on.

✅ Each laptop has `C:\token-app\app.jar`, `application.yml` with **its own** node name, and `start.bat`.

### B3. Stop the laptop from sleeping
A laptop that goes to sleep looks to the others exactly like a pulled cable. In an **admin** terminal, while on charger:
```
powercfg /change standby-timeout-ac 0
powercfg /change hibernate-timeout-ac 0
```
Also keep the laptops on charger during tests.

---

## Part C: Network

This part is for a **cable** network. For Wi-Fi, skip to [Part C-W](#part-c-w-network-over-wi-fi-instead-of-cable).

### C1. Connect the cables
Plug every laptop into the switch (or the router's LAN ports) with a network cable.

- **Switch only:** there's no DHCP server, so fixed IPs (C2) are required.
- **Router:** if its DHCP hands out `192.168.1.x`, either pick fixed IPs outside its DHCP range, or use the router's own subnet
  and change `interface` and `members` in every `application.yml` to match.

### C2. Give every laptop a fixed IP
**Windows: settings screen:**
Settings → Network & Internet → Ethernet → IP assignment → **Edit** → **Manual** → IPv4 **On**:

| Field | Laptop 1 | Laptop 2 | Laptop 3 |
|---|---|---|---|
| IP address | 192.168.1.10 | 192.168.1.11 | 192.168.1.12 |
| Subnet mask / prefix | 255.255.255.0 (24) | same | same |
| Gateway, DNS | leave empty | leave empty | leave empty |

**Windows: command line** (admin terminal). First find the adapter name:
```
netsh interface show interface
```
Then (replace `Ethernet` with the name shown, and `.10` with this laptop's address):
```
netsh interface ip set address name="Ethernet" static 192.168.1.10 255.255.255.0
```
**Linux:** `sudo nmcli con mod "Wired connection 1" ipv4.method manual ipv4.addresses 192.168.1.10/24`, then `sudo nmcli con up "Wired connection 1"`.

✅ `ipconfig` (Windows) or `ip addr` (Linux) shows the address on the **Ethernet** adapter.

### C3. Turn Wi-Fi off during tests
If Wi-Fi is connected to a network that also uses `192.168.1.x` (many home routers do), the interface pattern `192.168.1.*`
matches **two** adapters, and Hazelcast may pick the wrong one. Turn Wi-Fi off, or use a test subnet that nothing else uses
(for example `192.168.50.x`, then change `interface` and `members` everywhere).

### C4. Open the firewall
Run in an **admin** terminal on **every** laptop:
```
netsh advfirewall firewall add rule name="Token cluster Hazelcast" dir=in action=allow protocol=TCP localport=5801 remoteip=192.168.1.0/24 profile=any
netsh advfirewall firewall add rule name="Token cluster web"       dir=in action=allow protocol=TCP localport=8080 remoteip=192.168.1.0/24 profile=any
netsh advfirewall firewall add rule name="Token cluster ping"      dir=in action=allow protocol=icmpv4:8,any  remoteip=192.168.1.0/24 profile=any
```
- Port **5801** is Hazelcast (the laptops talking to each other), port **8080** is the web page, and the ping rule lets you test the cable.
- `profile=any` matters: Windows usually classes a network without internet as **Public**, and rules for "Private" alone would not apply.
- The first time Java starts, Windows may also show an **"Allow access"** popup. Allow it on both private and public networks.

To remove the rules after testing:
```
netsh advfirewall firewall delete rule name="Token cluster Hazelcast"
netsh advfirewall firewall delete rule name="Token cluster web"
netsh advfirewall firewall delete rule name="Token cluster ping"
```
**Linux (ufw):**
```
sudo ufw allow from 192.168.1.0/24 to any port 5801 proto tcp
sudo ufw allow from 192.168.1.0/24 to any port 8080 proto tcp
```

### C5. Check the connection
From laptop 1:
```
ping 192.168.1.11
ping 192.168.1.12
```
Repeat from laptops 2 and 3 to the other two.

✅ Every laptop gets replies from every other laptop. If not, check the cable, the IP and subnet (C2), and the ping rule (C4).

### C6. Set the clocks
The laptops have no internet time. Set the **same time zone** on all of them and set the clocks by hand to within a few seconds.
Token numbers and dates use Hazelcast's shared cluster time, but the web page shows a warning when a laptop's own clock is more than 60 s off.

---

## Part C-W: Network over Wi-Fi (instead of cable)

The app works over Wi-Fi with **no source code changes**. Hazelcast only needs the laptops to reach each other over TCP.
You change only the settings in each laptop's `application.yml`. The examples below assume the Wi-Fi network uses
`192.168.0.x`; use whatever subnet your Wi-Fi gives out.

> For the real pharmacy counters, prefer cable. Wi-Fi drops (interference, a busy channel, a weak signal) can make
> Hazelcast think a laptop has left, which moves data around in the middle of a sale. Wi-Fi is fine for this test app,
> as long as you know it adds that noise.

### CW1. Join all laptops to the same Wi-Fi network
Any of these works, and the network doesn't need internet:
- a Wi-Fi router or access point,
- a phone hotspot,
- a Windows **Mobile hotspot** on one laptop (Settings → Network & Internet → Mobile hotspot). That laptop takes part in the cluster too.

**Client isolation must be off.** Guest networks and some hotspots stop connected devices from talking to each other.
If each laptop has an IP but `ping` between them fails (CW6), this is the usual cause. Turn off "AP isolation" or
"client isolation" in the router settings, or use the main (non-guest) network.

### CW2. Give every laptop a fixed IP
The `members` list needs addresses that never change. Choose one:

- **DHCP reservation in the router (easiest).** In the router's admin page, reserve `192.168.0.10`, `.11` and `.12`
  for the three laptops' Wi-Fi MAC addresses. Find a laptop's MAC with `ipconfig /all`
  ("Physical Address" under the Wi-Fi adapter). Reconnect Wi-Fi afterwards.
- **Static IP on the laptop.** Settings → Network & Internet → Wi-Fi → *your network* → Properties →
  IP assignment → **Edit** → **Manual** → IPv4 **On**: IP `192.168.0.10` (`.11`, `.12`), prefix `24`.
  Pick addresses outside the router's DHCP range, so it never gives the same address to a phone.
  A static IP applies to that one Wi-Fi network only.

✅ `ipconfig` shows the fixed address on the **Wi-Fi** adapter.

### CW3. Change the settings on every laptop
In each laptop's `application.yml` (Part A6), set `interface` and `members` to the Wi-Fi addresses:
```yaml
app:
  node-name: LAPTOP-1              # different on each laptop
  cluster:
    interface: 192.168.0.*         # must match the Wi-Fi address
    members: 192.168.0.10,192.168.0.11,192.168.0.12
```
`members` must be identical on every laptop. If a network cable is also plugged in on the same subnet, unplug it,
so Hazelcast can't bind to the wrong adapter.

### CW4. Open the firewall
The same rules as C4, with `remoteip` set to the Wi-Fi subnet. In an **admin** terminal on every laptop:
```
netsh advfirewall firewall add rule name="Token cluster Hazelcast" dir=in action=allow protocol=TCP localport=5801 remoteip=192.168.0.0/24 profile=any
netsh advfirewall firewall add rule name="Token cluster web"       dir=in action=allow protocol=TCP localport=8080 remoteip=192.168.0.0/24 profile=any
netsh advfirewall firewall add rule name="Token cluster ping"      dir=in action=allow protocol=icmpv4:8,any  remoteip=192.168.0.0/24 profile=any
```

### CW5. Turn off Wi-Fi power saving
Laptops slow their Wi-Fi down when idle, and that can delay Hazelcast's heartbeats. On every laptop:
1. Plug in the charger and set **Settings → System → Power → Power mode** to **Best performance**.
2. **Device Manager → Network adapters →** *your Wi-Fi adapter* **→ Properties**:
   - **Power Management** tab: untick "Allow the computer to turn off this device to save power".
   - **Advanced** tab: set any "Power Saving Mode", "MIMO Power Save Mode" or similar option to off or maximum performance (if present).
3. Keep the laptops near the router or access point.

### CW6. Check the connection
From every laptop, `ping` the other two (as in C5).

✅ Every laptop gets replies. If not: check client isolation (CW1), the IPs (CW2) and the ping rule (CW4).

Then set the clocks (C6) and continue with Part D. The log line `MEMBER ADDED ... (this laptop)` must show the **Wi-Fi** address.

### CW7. Differences in the tests over Wi-Fi
| Topic | What changes |
|---|---|
| "Pull the cable" (scenarios e, g) | Turn on **airplane mode** on that laptop, or switch its Wi-Fi off. The others notice after the heartbeat timeout, exactly like a pulled cable. Switching Wi-Fi back on starts the split-brain merge. |
| Short signal drops | Tolerated up to `heartbeat-timeout-seconds` (15 s). If laptops are often removed and re-added on their own, raise it to `30` in every `application.yml`. |
| Timings | Failover times vary more than on cable. Don't compare Wi-Fi and cable results directly. |

---

## Part D: Start the cluster

### D1. Start laptop 1
Double-click `start.bat` (or run it from a terminal).

✅ Within about 20 s the window shows:
- `Members {size:1 ...}` and `MEMBER ADDED   LAPTOP-1 [192.168.1.10]:5801 (this laptop)`. **Check that the IP is the Ethernet address.**
  If it is the Wi-Fi address, go back to C3.
- `Started TokenClusterApplication`.
- `RELOAD waiting: cluster is below the minimum member count`. **This is normal**: one laptop alone is below `min-members: 2`.

Open `http://localhost:8080`. The header shows **members 1** and **writes REFUSED** in red. This is expected until laptop 2 joins.

Lines like `Could not connect to: /192.168.1.11:5801` are normal while the other laptops are not started yet.

### D2. Start laptop 2
Double-click its `start.bat`.

✅ On **both** laptops:
- The log shows `MEMBER ADDED` for the other laptop and `Members {size:2 ...}`.
- The log shows `RELOAD <date>: loaded N tokens from local DB, ...`.
- The page shows **members 2** and **writes allowed** in green.

### D3. Start laptop 3
✅ All three pages show **members 3**, **cluster safe** green and **writes allowed** green.

### D4. Final check
1. On laptop 1, open the page and click **Seed tokens** (20) in the Test panel.
2. On laptop 2 and 3 the tokens appear within 2 s. The **Members** table shows owned and backup entries spread over all three.
3. Open another laptop's page over the network, for example `http://192.168.1.11:8080` from laptop 1. It works too.
4. Optional: from laptop 1, `Test-NetConnection 192.168.1.11 -Port 5801` (PowerShell) shows `TcpTestSucceeded : True`.

🎉 The cluster is running. Continue with the test scenarios in [README.md](README.md#1-test-script).

### Useful addresses on every laptop
| What | Address |
|---|---|
| Web page | `http://localhost:8080` |
| Swagger UI (call the REST API by hand) | `http://localhost:8080/swagger-ui.html` |
| H2 console (this laptop's database) | `http://localhost:8080/h2-console`, JDBC URL `jdbc:h2:file:./data/tokens-LAPTOP-1` |

### Stopping
- **Ctrl+C** in the window: normal, graceful stop.
- **Safe shutdown this laptop** button on the page: waits until the others hold a backup of everything, then stops.
- Closing the window or ending `java.exe` in Task Manager kills the app (used in test scenario e).

---

## Part E: Updating to a new version

1. On the build PC: `git pull`, then `mvn clean package`.
2. Stop the app on **all** laptops.
3. Replace `app.jar` in every laptop's folder with the new one. Keep `application.yml`, `start.bat` and the `data\` folder.
4. Start the laptops again (Part D). The tokens come back from each laptop's `data\` folder.

Never run different `app.jar` versions in the same cluster.

### Starting from an empty database
Stop **all** laptops and delete the `data\` folder on **every** laptop.
If even one laptop keeps its `data\` folder, its tokens are loaded back into the cluster when it starts.

---

## Part F: Trying it on one PC (no LAN)

Use this to learn the app or check the logic before setting up the laptops. Open three terminals in the project folder
(after A4) and run one command in each:
```
java -jar target/app.jar --app.node-name=PC-1 --app.cluster.port=5801 --server.port=8081 --app.cluster.interface=127.0.0.1 "--app.cluster.members=127.0.0.1:5801,127.0.0.1:5802,127.0.0.1:5803"
java -jar target/app.jar --app.node-name=PC-2 --app.cluster.port=5802 --server.port=8082 --app.cluster.interface=127.0.0.1 "--app.cluster.members=127.0.0.1:5801,127.0.0.1:5802,127.0.0.1:5803"
java -jar target/app.jar --app.node-name=PC-3 --app.cluster.port=5803 --server.port=8083 --app.cluster.interface=127.0.0.1 "--app.cluster.members=127.0.0.1:5801,127.0.0.1:5802,127.0.0.1:5803"
```
- Keep the quotes around `--app.cluster.members`: PowerShell would otherwise split the list at the commas.
- You can add the JVM flags from `start.bat` between `java` and `-jar`. Without them Hazelcast only logs a warning.
- Open `http://localhost:8081`, `:8082` and `:8083`, one per tab.
- For a single instance, add `--app.cluster.min-members=1`. Otherwise it refuses all reads and writes while alone.

One PC tests the logic (scenarios a–f, h, i), but not the network. A pulled cable, the heartbeat timeout, split brain (g),
interface binding and the firewall need real laptops.

---

## Troubleshooting

| Problem | Cause and fix |
|---|---|
| `java` is not recognised, or `UnsupportedClassVersionError` | Java is missing or older than 21. Install JDK/JRE 21 and open a new terminal. |
| Laptops stay at **members 1** | They can't reach each other on port 5801. Check in this order: `ping` (C5), firewall rules (C4), the IP on the Ethernet adapter (C2), `interface` pattern and `members` list are identical on all laptops, `cluster.name` is the same everywhere. |
| Log shows the **Wi-Fi** address in `MEMBER ADDED ... (this laptop)` | The `interface` pattern matches Wi-Fi too. Turn Wi-Fi off or use a different test subnet (C3). |
| **writes REFUSED** although 2 laptops run | They are not in the same cluster: see "members 1" above. |
| Wi-Fi: each laptop has an IP but `ping` fails | Client/AP isolation is on (guest network, some hotspots). Turn it off or use the main network (CW1). |
| Wi-Fi: laptops are removed and re-added on their own | Weak signal or Wi-Fi power saving. Turn power saving off (CW5), move closer to the router, or raise `heartbeat-timeout-seconds` to 30 (CW7). |
| Wi-Fi: a laptop's IP changed after reconnecting | No fixed IP. Set a DHCP reservation or a static IP (CW2), and check that `members` still matches. |
| `Port 8080 was already in use` or `Address already in use` (5801) | The app (or something else) is already running on this laptop. Stop it, or start with `--server.port=8081` / `--app.cluster.port=5802` (and add that port to `members` everywhere). |
| Page shows **503 CLUSTER_CHANGING** for a few seconds | A laptop just left and its data is moving. Normal; it clears by itself. |
| Page shows **503 BELOW_MIN_MEMBERS** | Fewer laptops than `min-members` are connected. Start another laptop, or reconnect the cable. |
| Clock warning in the header | That laptop's clock is more than 60 s off. Set it by hand (C6). |
| Many `Could not connect to ...` lines | Normal while other laptops are still off. A problem only if it continues after they are running. |
| Build: `Failed to delete target\app.jar` | The app is running from that jar. Stop it, then build again. |
| IntelliJ: `Driver class org.h2.Driver not found` | IntelliJ hasn't loaded the Maven dependencies. Reload the Maven project (A5). |
| Old tokens come back after deleting `data\` | Another laptop still had its `data\` folder. Delete it on all laptops (Part E). |

---

## Reference: configuration

Every key can be set in `application.yml` next to the jar, or on the command line as `--key=value`.

| Key | Default | Meaning |
|---|---|---|
| `app.node-name` | LAPTOP-1 | Shown on the page and written on every token change. Also names the H2 file `./data/tokens-<node-name>`. |
| `app.cluster.name` | TOKEN-TEST | Only members with the same name join each other. |
| `app.cluster.port` | 5801 | Hazelcast port. No auto-increment: the firewall and member list need one known port. |
| `app.cluster.interface` | 192.168.1.* | Hazelcast binds **only** to the adapter with a matching IP (not Wi-Fi, VPN or Docker). |
| `app.cluster.members` | .10,.11,.12 | TCP-IP join list, the same on every laptop. Multicast is off. |
| `app.cluster.backup-count` | 1 | Synchronous backups. Use 2 with 3+ laptops to survive two failures at once. |
| `app.cluster.min-members` | 2 | Split-brain protection: with fewer members, reads and writes are refused. `1` switches it off (single-laptop demo). |
| `app.cluster.heartbeat-timeout-seconds` | 15 | How long a silent member (cable pulled, power off) is kept before it is removed. |
| `server.port` | 8080 | Web page and REST API port. |

## Reference: JVM flags

Hazelcast recommends these flags on Java 9 and later. They are in `start.bat`.

| Flag | Why |
|---|---|
| `--add-modules java.se` | Makes every Java SE module visible, including the management modules Hazelcast reads metrics from. |
| `--add-exports java.base/jdk.internal.ref=ALL-UNNAMED` | Lets Hazelcast use the JDK's internal `Cleaner` to free off-heap buffers promptly. |
| `--add-opens java.base/java.lang=ALL-UNNAMED` | Reflection on core classes, used by serialization and some internal optimisations. |
| `--add-opens java.base/sun.nio.ch=ALL-UNNAMED` | Lets Hazelcast tune NIO selectors and sockets (fewer allocations, lower latency). |
| `--add-opens java.management/sun.management=ALL-UNNAMED` | Reads JVM/OS metrics (for example free physical memory) for its health monitor. |
| `--add-opens jdk.management/com.sun.management.internal=ALL-UNNAMED` | Same, for the `com.sun.management` OS metrics. |

Without these flags Hazelcast still works. It logs warnings and falls back to slower code paths.
