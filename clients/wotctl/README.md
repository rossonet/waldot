# wotctl – la riga di comando di WaldOT

`wotctl` è l'interfaccia a riga di comando di WaldOT. Non è interattiva ed è
pensata per gli script bash, le pipe e i container. Si collega a un server
WaldOT via OPC UA con il client v2 (`waldot-client`) e ne espone tutte le
funzioni:

| Area                    | Comandi                                                        |
|-------------------------|----------------------------------------------------------------|
| server                  | `about` (`--structured`: campi nominati, dimensione del grafo, uptime) |
| grafo                   | `query` (`--text`, `--graphson`, `--table`, `--round N`), `describe` |
| comandi WaldOT          | `commands list` (`--name GLOB`, `--path TESTO`, `--full`), `commands call` (globali o `--element`) |
| modifica del grafo      | `vertex add/delete`, `edge add/delete`, `property get/set` (`set --value-file FILE`) |
| backup                  | `snapshot export`, `snapshot import [--clear]`, `snapshot clear --yes` |
| disegno del grafo       | `render` (SVG o Graphviz DOT, con filtri e layout; `--include-neighbors`) |
| spazio degli indirizzi  | `browse`, `read`, `write`, `call`, `resolve`                   |
| sottoscrizioni          | `subscribe` (proprietà `-p`, nodi `-n`, eventi `-e`)           |
| shell                   | `completion` (script di autocompletamento bash/zsh)            |
| plugin                  | comandi aggiunti da altri moduli ([Plugin](#plugin))           |

La guida completa, in italiano, è integrata nel comando:

```bash
wotctl --help
wotctl help subscribe
wotctl snapshot import --help
```

## Compilazione ed esecuzione

```bash
./gradlew :wotctl:shadowJar                     # fat jar eseguibile
java -jar waldot/clients/wotctl/build/libs/wotctl.jar --help

./gradlew :wotctl:installDist                   # distribuzione in build/install/wotctl
waldot/clients/wotctl/build/install/wotctl/bin/wotctl about
```

Un alias comodo: `alias wotctl='java -jar /percorso/wotctl.jar'`.

Per un eseguibile che non richiede Java vedi [Binario nativo](#binario-nativo).

## Autocompletamento

`wotctl completion` scrive su stdout lo script di autocompletamento, generato da
picocli a partire dai comandi. Completa:
- comandi, sottocomandi e opzioni;
- i valori delle opzioni con un insieme fisso di valori (`-o`,
  `--security-policy`, `--security-mode`, `--type`, le opzioni di `render`,
  `--trigger`, `--attribute`, …);
- i nomi dei file.

```bash
# solo nella shell corrente
source <(wotctl completion)

# per l'utente corrente (bash)
mkdir -p ~/.local/share/bash-completion/completions
wotctl completion > ~/.local/share/bash-completion/completions/wotctl

# zsh (in ~/.zshrc)
autoload -U +X compinit && compinit
autoload -U +X bashcompinit && bashcompinit
source <(wotctl completion)
```

Lo script si trova già pronto anche nelle distribuzioni:
- `completion/wotctl_completion` in `installDist`/`distZip`;
- `completion/wotctl_completion` nell'archivio del binario nativo.

Il task `./gradlew :wotctl:completionScript` lo genera in `build/completion/`.

## Plugin

Altri moduli possono aggiungere comandi a `wotctl` senza modificarlo, con la SPI
`net.rossonet.waldot.cli.spi`:

```java
public class AcmePlugin implements WotctlPlugin {
    public String name() { return "acme"; }
    public void register(final WotctlCommands commands) {
        commands.add(AcmeCommand.class)                    // wotctl acme ...
                .add("snapshot", AcmeCheckCommand.class);  // wotctl snapshot acme-check
    }
}
```

- **Scoperta**: i plugin si dichiarano in
  `META-INF/services/net.rossonet.waldot.cli.spi.WotctlPlugin` e si trovano con `ServiceLoader`.
  Un nome già usato è un errore.
- **Trasporti dell'endpoint**: un plugin può gestire endpoint con uno schema diverso da
  `opc.tcp` (per esempio `ice://<rtu>` della distribuzione `logica`) con
  `net.rossonet.waldot.cli.spi.EndpointTransport`, dichiarato in
  `META-INF/services/net.rossonet.waldot.cli.spi.EndpointTransport`. Prima della connessione
  `ClientCommand` (e `session_open` del server MCP) apre il canale, si collega al suo endpoint
  locale e forza sull'endpoint scoperto l'host e la porta del canale
  (`--force-endpoint-url` accetta `HOST`, `HOST:PORTA` o un URL); il canale si chiude con il
  client. `example()` (per esempio `ice://<rtu>`) compare nella guida di `--endpoint`
  ("Anche gli endpoint dei plugin: ...").
- **Comportamento**: i comandi sono normali comandi picocli. Estendono `ClientCommand`
  (connessione, `-o`, codici di uscita) o `CommandGroup`, e ricevono la guida in italiano, i
  codici di uscita e l'autocompletamento del core. `wotctl --version` elenca i plugin.
- **Distribuzione**: il binario nativo non carica jar a runtime, quindi i plugin entrano in build.
  Un modulo di distribuzione dipende dal progetto `:wotctl` e dai plugin e applica `gradle/wotctl-cli.gradle`,
  ottenendo fat jar, installDist con lo script di completamento, binario nativo e archivio.
- **Nome dell'eseguibile**: una distribuzione può avere un nome proprio (`ext.cliName`, con
  `cliDescription` e `cliMcpName`): il build scrive la risorsa
  `net/rossonet/waldot/cli/cli-identity.properties`, letta da `CliIdentity`
  (`net.rossonet.waldot.cli.spi`). Guida, esempi, messaggi d'errore, completamento e
  `--version` usano quel nome; wotctl, senza la risorsa, resta `wotctl`. Nei testi dei comandi
  il nome si scrive `${ROOT-COMMAND-NAME}` (variabile di picocli), nei messaggi costruiti a
  runtime `CliIdentity.get().name()`; variabili d'ambiente e stato locale dell'eseguibile si
  ricavano da `CliIdentity` (`envName`, `cacheDir`), mentre `WALDOT_*` sono comuni a tutti.
- **Moduli dei plugin**: applicano `gradle/wotctl-plugin.gradle`, che fornisce la dipendenza
  `compileOnly` da wotctl, le test fixtures (`CliTestSupport`, `CommandTestBase`, `MockClient`)
  e il task `nativeMetadata` per i metadati di native-image raccolti con l'agent.
- **Esempi**: un plugin di riferimento e le distribuzioni si trovano in wot-addons
  (`wotctl-addons/`, per esempio `wotctl-clarabella` con il binario `muuh`).
  Il core di wotctl non ha comandi propri per `type list/describe`, `file list/get`,
  `run script`, `jexl check` e `directory content` del server: li aggiunge il plugin
  `wotctl-plugin-tools` di wot-addons (`type`, `file`, `script run`, `jexl check`,
  `jexl contexts`, `directory content`, `rules`); dal core si chiamano con `commands call`.

## Regole per gli script

- **stdout contiene solo i dati**, una riga alla volta e con flush immediato.
  Log, avvisi ed errori vanno su **stderr**. Il livello predefinito è `warn`;
  `-v`, `-vv` e `-vvv` aumentano il dettaglio, e lo stesso vale per la
  variabile `WALDOT_LOG_LEVEL`.
- **Formato** con `-o`:
  - `text`: leggibile (predefinito);
  - `json`: un unico documento;
  - `jsonl`: un oggetto per riga;
  - `value`: solo i valori;
  - `topic`: solo con `subscribe`.
- **Codici di uscita**:

  | Codice | Significato                                                  |
  |--------|--------------------------------------------------------------|
  | 0      | successo, anche se il processo a valle ha chiuso la pipe     |
  | 1      | errore del comando sul server                                |
  | 2      | uso errato (rilevato prima di collegarsi al server)          |
  | 3      | connessione fallita, persa o scaduta                         |
  | 130    | interrotto con SIGINT (Ctrl-C)                               |

- I NodeId in forma OPC UA contengono `;` e nella shell vanno tra apici:
  `'ns=2;s=sensor-1'`. In alternativa basta l'identificatore (`sensor-1`).

## Connessione

Le opzioni di connessione vanno dopo il nome del comando. Ognuna ha anche una
variabile d'ambiente `WALDOT_*`, usata quando l'opzione non è indicata (comodo
con `docker run -e`):

| Opzione | Variabile | Note |
|---|---|---|
| `--endpoint` | `WALDOT_ENDPOINT` | predefinito `opc.tcp://localhost:12686/waldot` |
| `--security-policy` | `WALDOT_SECURITY_POLICY` | None, Basic128Rsa15, Basic256, Basic256Sha256, Aes128_Sha256_RsaOaep, Aes256_Sha256_RsaPss |
| `--security-mode` | `WALDOT_SECURITY_MODE` | None, Sign, SignAndEncrypt |
| `--username` | `WALDOT_USERNAME` | password da `--password-file` o da `WALDOT_PASSWORD` (non esiste `--password`) |
| `--password-file` | `WALDOT_PASSWORD_FILE` | prima riga del file, `-` = stdin |
| `--identity-cert`, `--identity-key` | `WALDOT_IDENTITY_CERT`, `WALDOT_IDENTITY_KEY` | identità X509 in PEM (chiave PKCS#8 o PKCS#1 non cifrata) |
| `--keystore`, `--keystore-password` | `WALDOT_KEYSTORE`, `WALDOT_KEYSTORE_PASSWORD` | certificato applicativo del client |
| `--trust-all` | `WALDOT_TRUST_ALL` | accetta qualunque certificato del server (solo test) |
| `--force-endpoint-url` | `WALDOT_FORCE_ENDPOINT_URL` | server dietro NAT o in un container |
| `--application-uri`, `--agent-name` | `WALDOT_APPLICATION_URI`, `WALDOT_AGENT_NAME` | |
| `--connect-timeout`, `--request-timeout`, `--session-timeout`, `--keepalive-timeout` | `WALDOT_CONNECT_TIMEOUT`, … | durate: `500ms`, `10s`, `2m`, `1m30s`, `PT10S`, `10` |
| `--reconnect-initial`, `--reconnect-max`, `--reconnect-attempts` | `WALDOT_RECONNECT_*` | backoff esponenziale; 0 tentativi = nessun limite |
| `--namespace-uri`, `--commands-root` | `WALDOT_NAMESPACE_URI`, `WALDOT_COMMANDS_ROOT` | |

Altre variabili:
- `WALDOT_OUTPUT`: formato predefinito;
- `WALDOT_LOG_LEVEL`: livello di log.

## Esempi

```bash
# server
wotctl about --structured -o json     # {product, version, commit, branch, build_date, ..., vertices, edges, start_time, uptime_s, raw}

# interrogazioni
wotctl query "g.V().count()" -o value
wotctl query -o jsonl "g.V().hasLabel('sensor')" | jq -r .id
wotctl query --table --round 2 "g.V().has('type','zona').valueMap('t-ambiente','setpoint')" -o json   # {columns, rows}
wotctl describe sensor-1 -o json

# comandi del server: forma breve {name, path, inputs:["nome:Tipo"], outputs} in JSON,
# oggetto completo con --full o quando il filtro trova un solo comando
wotctl commands list --path iec60870-5-104 -o json
wotctl commands list --name 'create*rule*' -o json
wotctl commands call 'type describe' sim:generator -o value | jq .   # schema delle proprietà del tipo
wotctl commands call run-once --element rule-1 -o json               # comando di vertice di una regola

# modifica del grafo
wotctl vertex add --id sensor-1 --label sensor -P zone=A
wotctl edge add --label feeds --from pump-3 --to tank-1
wotctl property set sensor-1 setpoint 21.5
wotctl property set rule-1 action --value-file azione.jexl   # valore letto da un file
wotctl property set zona-1 guasto ""                         # valore vuoto
wotctl property get sensor-1 setpoint -o value
wotctl vertex delete sensor-1

# backup e ripristino
wotctl snapshot export -f grafo.json.gz
wotctl snapshot import --clear -f grafo.json.gz

# disegno del grafo (SVG con layout Eclipse ELK calcolato dal server)
wotctl render -f impianto.svg --group-by directory
wotctl render -f plc.svg --root plc-1 --depth 2 --include-runtime --include-ephemeral
wotctl render -f regole.svg --edge-label fire --edge-label link-to --no-isolated
wotctl render -f linea1.svg --directory impianto/linea1 --include-neighbors   # anche i vertici collegati fuori selezione
wotctl render -f grafo.dot && dot -Tpng grafo.dot -o grafo.png

# spazio degli indirizzi OPC UA
wotctl browse --depth 2
wotctl read sensor-1/temperature -o value
wotctl write sensor-1/setpoint 22
wotctl resolve Server ServerStatus CurrentTime

# sottoscrizioni verso MQTT (mosquitto_pub -l pubblica una riga di stdin per messaggio)
wotctl subscribe -p sensor-1:value -o value | mosquitto_pub -t waldot/sensor-1 -l
wotctl subscribe -p s1:value -p s2:value -e s1 -o topic --topic-prefix waldot \
  | while read -r t p; do mosquitto_pub -t "$t" -m "$p"; done

# fine dopo 10 notifiche o dopo un'ora
wotctl subscribe -p s1:value --count 10 -o jsonl
wotctl subscribe -p s1:value --duration 1h -o jsonl >> registro.jsonl
```

## Docker

L'immagine si costruisce dalla radice del repository con
[`docker/Dockerfile.waldot-client`](../../../docker/Dockerfile.waldot-client).
L'`ENTRYPOINT` è `java -jar /app/wotctl.jar`, quindi gli argomenti di
`docker run` arrivano direttamente alla CLI:

```bash
docker build -f docker/Dockerfile.waldot-client -t rossonet/waldot-client .
docker run --rm -e WALDOT_ENDPOINT=opc.tcp://server:12686/waldot rossonet/waldot-client subscribe -p s1:value
docker run --rm -v "$PWD:/data" -e WALDOT_ENDPOINT=opc.tcp://server:12686/waldot \
  rossonet/waldot-client snapshot export -f /data/grafo.json.gz
```

## Binario nativo

`wotctl` si può compilare con GraalVM Native Image in un eseguibile che non
richiede Java. Analisi, alternative e misure sono in
[docs/native-image.md](docs/native-image.md).

Prerequisito: GraalVM per JDK 25, **25.0.2 o successivo**, indicato con
`GRAALVM_HOME`. La build normale e i test non richiedono GraalVM.

```bash
export GRAALVM_HOME=~/.local/jvm/graalvm-jdk-25.0.4+7.1
./gradlew --max-workers=1 :wotctl:nativeCompile     # build/native/nativeCompile/wotctl
./gradlew --max-workers=1 :wotctl:nativeSmokeTest   # test sul binario prodotto
./gradlew --max-workers=1 :wotctl:nativeDist        # build/distributions/wotctl-<versione>-linux-<arch>.tar.gz

# test anche contro un server WaldOT reale
WOTCTL_SMOKE_ENDPOINT=opc.tcp://localhost:12686/waldot ./gradlew :wotctl:nativeSmokeTest
```

Senza GraalVM sulla macchina, con Docker (binario statico per amd64, dinamico
glibc per arm64), dalla radice del repository:

```bash
docker buildx build --platform linux/amd64 -f docker/Dockerfile.build-wotctl \
  --output type=local,dest=./output .
```

Il workflow GitHub `release-wotctl-native.yml` di wot-addons (avvio manuale)
compila con lo stesso Dockerfile il binario amd64 e lo pubblica come artifact
`wotctl-linux-amd64` (la build arm64 è disattivata).

Aggiornamento dei metadati di reflection dopo modifiche al codice, raccolti con
il tracing agent di GraalVM durante i test unitari:

```bash
./gradlew :wotctl:test -Pagent --rerun-tasks
./gradlew :wotctl:nativeMetadata   # src/main/resources/META-INF/native-image/net.rossonet.waldot/wotctl/
```

## Struttura del codice

- `net.rossonet.waldot.cli.WaldotCli`: main, gestione degli errori e dei codici di
  uscita, configurazione del log (slf4j-simple su stderr).
- `net.rossonet.waldot.cli.support`:
  - opzioni di connessione (`ConnectionOptions`, mappate su
    `WaldotClientConfigurationBuilder`);
  - output (`Printer`, `Json`);
  - durate, PEM, valori tipizzati;
  - candidati dell'autocompletamento (`Completions`).
- `net.rossonet.waldot.cli.commands`: un comando picocli per classe.

Test:
- i test unitari sono in questo modulo (`./gradlew :wotctl:test`). I comandi
  girano su un client Mockito (`MockClient`, `CommandTestBase`); il report di
  copertura JaCoCo è in `build/reports/jacoco/test/html/`;
- quelli con il server embedded sono in `waldot-namespace`
  (`net.rossonet.waldot.client.integration.WaldotCliIntegrationTest`);
- quelli sul binario nativo sono in `src/nativeSmokeTest` (task `nativeSmokeTest`).

Il modulo dipende solo da `waldot-client` (e da `waldot-deps`). Non deve
dipendere da `waldot-namespace`: Eclipse segnalerebbe un ciclo, perché
`waldot-namespace` usa il progetto `:wotctl` nei suoi test.

## Licenza

Apache License 2.0, come tutto il progetto WaldOT. Vedi il file [LICENSE](LICENSE).
