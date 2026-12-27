# web3coverage crypto for JetBrains IDEs

Crypto prices, news, market overview and token unlocks from [web3coverage](https://web3coverage.com/en/?utm_source=jetbrains&utm_medium=addon&utm_campaign=readme) inside IntelliJ IDEA, PyCharm, WebStorm and other JetBrains IDEs.

- Bitcoin price and 24h change in the status bar. Pick another coin in Settings, Tools, web3coverage.
- Tool window with the top 50 coins, the latest headlines, the market overview with the Fear and Greed index, and token unlocks for the next 30 days.
- Double-click a row to open it on web3coverage.com.

Free. No account and no API key.

## Install

In the IDE open Settings, Plugins, Marketplace, search for **web3coverage** and click Install. Or get it from [JetBrains Marketplace](https://plugins.jetbrains.com/plugin/37601-web3coverage-crypto).

## Privacy and network use

The plugin sends requests only to `https://web3coverage.com/mcp` to read public market data. It sends no personal data, no telemetry and nothing about your projects. Data refreshes every 2 minutes while the IDE is open.

## Build

```
gradle buildPlugin
gradle test verifyPlugin
```

Requires JDK 21 and Gradle 9. The plugin zip appears in `build/distributions`.

## License

MIT
