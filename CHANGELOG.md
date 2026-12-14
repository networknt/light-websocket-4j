# Change Log

## Unreleased

- The WebSocket router now caps messages in both directions at 16 MiB by default, including for existing deployments. Set `websocket-router.maxMessageSize` in bytes to accommodate larger messages. If configured, stricter Undertow limits still apply to client traffic.
- The WebSocket router now closes the connection when a backend message send exceeds 30 seconds, including for existing deployments. Set `websocket-router.sendTimeoutMs` in milliseconds to adjust the deadline.

## [2.5.1](https://github.com/networknt/light-websocket-4j/tree/2.5.1) (2026-11-21)

**Commits:**

- upgrade to version 2.5.1 before release in 2.x branch ([91a84f4](https://github.com/networknt/light-websocket-4j/commit/91a84f47d4a60d9c8ba966c640a07e76d7d7522c)) (by Steve Hu)
- upgrade logback to 1.6.8 from 1.6.7 ([67a55b9](https://github.com/networknt/light-websocket-4j/commit/67a55b94031b556000cd6a57634d55f3dace095e)) (by Steve Hu)
- upgrade logback to 1.6.7 from 1.6.6 ([ebdf35a](https://github.com/networknt/light-websocket-4j/commit/ebdf35acfcfc9b26b8c3d108773590e1542a70f0)) (by Steve Hu)
- upgrade maven-version to 2.25.2 from 2.23.0 ([dabdca1](https://github.com/networknt/light-websocket-4j/commit/dabdca1f4a0aed80146335edeee7cb4d95d1340e)) (by Steve Hu)
- upgrade maven-surefire to 3.6.1 from 3.6.0 ([8b010a9](https://github.com/networknt/light-websocket-4j/commit/8b010a9a61442f46b36a2dbf87c103b9fde7e6d0)) (by Steve Hu)
- upgrade to version 2.5.1-SNAPSHOT after release in 2.x branch ([35173ab](https://github.com/networknt/light-websocket-4j/commit/35173ab15058dea9df18f67c5fde69eb9a5e686a)) (by Steve Hu)

## [2.5.0](https://github.com/networknt/light-websocket-4j/tree/2.5.0) (2026-11-04)

**Commits:**

- upgrade to version 2.5.0 before release in 2.x branch ([0f62191](https://github.com/networknt/light-websocket-4j/commit/0f62191ec61dd6cd5957a4bf6526d0ee0a18bac5)) (by Steve Hu)
- upgrade to version 2.5.0-SNAPSHOT after release in 2.x branch ([91cc305](https://github.com/networknt/light-websocket-4j/commit/91cc305e8e7470369a735e6e5486f46f9472d8d9)) (by Steve Hu)
- upgrade commons-codec to 1.23.0 from 1.22.1 ([11441a9](https://github.com/networknt/light-websocket-4j/commit/11441a971cca24d42129013d2de34ff104aa8c21)) (by Steve Hu)
- upgrade jackson to 2.22.4 from 2.22.3 ([c31705a](https://github.com/networknt/light-websocket-4j/commit/c31705a8e466ef9abfda6cd61cff5041d4a98aae)) (by Steve Hu)
- upgrade logback to 1.6.6 from 1.6.5 ([a8f78c5](https://github.com/networknt/light-websocket-4j/commit/a8f78c5a5d38282c185d3c5e6fc397e149524019)) (by Steve Hu)
- upgrade maven-version to 2.23.0 from 2.22.0 ([048acd9](https://github.com/networknt/light-websocket-4j/commit/048acd97ee4873be85501dd68924128fbac2b905)) (by Steve Hu)
- upgrade to version 2.4.2-SNAPSHOT after release in master branch ([2283f66](https://github.com/networknt/light-websocket-4j/commit/2283f6643a65896facb0e50eb2432ac496d7c62d)) (by Steve Hu)

## [2.4.1](https://github.com/networknt/light-websocket-4j/tree/2.4.1) (2026-10-11)

**Commits:**

- upgrade to version 2.4.1 before release in master branch ([81068bc](https://github.com/networknt/light-websocket-4j/commit/81068bcc5b1185e671cf595023856afc3209d025)) (by Steve Hu)
- upgrade maven-gpg to 3.2.8 from 3.2.7 ([5a37253](https://github.com/networknt/light-websocket-4j/commit/5a37253e456e6e27b47e5f5f739c513ddf0a97e6)) (by Steve Hu)
- build: upgrade JUnit to 6.1.3 ([0b3fe12](https://github.com/networknt/light-websocket-4j/commit/0b3fe128f3ed0a8484b0177736fc3e3b41e4f83f)) (by Steve Hu)
- upgrade commons-codec from 1.18.0 to 1.22.1 ([52536ec](https://github.com/networknt/light-websocket-4j/commit/52536ec4c8b7bba43cde8bf41df123ac0e3578b3)) (by Steve Hu)
- upgrade udertow to 2.4.4.Final from 2.4.1.Final ([00d90c7](https://github.com/networknt/light-websocket-4j/commit/00d90c7509118939a3bf93bf360ed007c30f6c2a)) (by Steve Hu)
- upgrade logback to 1.6.5 from 1.6.3 ([77a5d0c](https://github.com/networknt/light-websocket-4j/commit/77a5d0c3b484b8fc3c316f372aecd38136ca52c7)) (by Steve Hu)
- upgrade to version 2.4.1-SNAPSHOT after release in master branch ([e2af0bf](https://github.com/networknt/light-websocket-4j/commit/e2af0bfe3c0b1cfe61c224e567ae3d5f85ad97ee)) (by Steve Hu)

## [2.4.0](https://github.com/networknt/light-websocket-4j/tree/2.4.0) (2026-10-07)

**Commits:**

- upgrade to version 2.4.0 before release in master branch ([cba262f](https://github.com/networknt/light-websocket-4j/commit/cba262f652ea6ace3ce6a116d700bff53768a876)) (by Steve Hu)
- upgrade maven-javadoc to 3.12.0 from 3.4.1 ([f39d9ff](https://github.com/networknt/light-websocket-4j/commit/f39d9ff4f6594bd109620c9344c1fb252b0899c3)) (by Steve Hu)
- upgrade maven-version to 2.22.0 from 2.4 ([f6e5389](https://github.com/networknt/light-websocket-4j/commit/f6e5389e70fe15839ae2f813e85cb0cea67ec5ae)) (by Steve Hu)
- upgrade slf4j to 2.0.20 from 2.0.19 ([438c014](https://github.com/networknt/light-websocket-4j/commit/438c014c0fb821f82a6e0d309b7a4f2ef3d105d5)) (by Steve Hu)
- upgrade jackson to 2.22.3 from 2.22.1 ([1cdfc7d](https://github.com/networknt/light-websocket-4j/commit/1cdfc7da29a6ad5810c46d206d2e1a431f64a40e)) (by Steve Hu)
- upgrade to version 2.3.8-SNAPSHOT after release in master branch ([cd8ad1c](https://github.com/networknt/light-websocket-4j/commit/cd8ad1ca3a5c5853f84ee1bc52975ef8d76031ef)) (by Steve Hu)
- upgrade slf4j to 2.0.19 from 2.0.17 ([03ed65a](https://github.com/networknt/light-websocket-4j/commit/03ed65afd4ffc82dc238ab40c9f392cad93873f7)) (by Steve Hu)
- upgrade maven-surefire to 3.6.0 ([df48c67](https://github.com/networknt/light-websocket-4j/commit/df48c67e49d0489da77cbed01ee437356c78a655)) (by Steve Hu)
- upgrade logback to 1.6.3 from 1.5.37 ([be5a20e](https://github.com/networknt/light-websocket-4j/commit/be5a20e988d907d479078079cc7ea679672b20ac)) (by Steve Hu)
- Remove obsolete javadoc-packagelist-maven-plugin workaround ([14c609e](https://github.com/networknt/light-websocket-4j/commit/14c609e020d6572dfd38b22028bfb94444934cbd)) (by Steve Hu)
- upgrade actions/checkout ([c6d14c0](https://github.com/networknt/light-websocket-4j/commit/c6d14c04b3c09751d52ed0df2c1bf51073ed3a66)) (by Steve Hu)
- upgrade central-publishing-maven to 0.11.0 from 0.7.0 ([e733621](https://github.com/networknt/light-websocket-4j/commit/e73362177b0fe2929f2657dc7de808fbc8861d1a)) (by Steve Hu)
- fixes #23 Fix cached-map identity mismatch in all three WebSocket config loaders ([147a4b2](https://github.com/networknt/light-websocket-4j/commit/147a4b2e296e0bd4ac24af731a0e51f00e0dd6ad)) (by Steve Hu)
- upgrade to version 2.3.8-SNAPSHOT after release in master branch ([ff225e3](https://github.com/networknt/light-websocket-4j/commit/ff225e3aa74b12cfed1e9ee05c00933ce1cac69c)) (by Steve Hu)

## [2.3.7](https://github.com/networknt/light-websocket-4j/tree/2.3.7) (2026-08-12)


**Merged pull requests:**


## [2.3.6](https://github.com/networknt/light-websocket-4j/tree/2.3.6) (2026-08-05)


**Merged pull requests:**


## [2.3.5](https://github.com/networknt/light-websocket-4j/tree/2.3.5) (2026-07-29)


**Merged pull requests:**




## [2.3.4](https://github.com/networknt/light-websocket-4j/tree/2.3.4) (2026-05-05)


**Merged pull requests:**




## [2.3.3](https://github.com/networknt/light-websocket-4j/tree/2.3.3) (2026-02-19)


**Merged pull requests:**




## [2.3.2](https://github.com/networknt/light-websocket-4j/tree/2.3.2) (2026-02-02)


**Merged pull requests:**




## [2.3.1](https://github.com/networknt/light-websocket-4jy/tree/2.3.1) (2025-09-19)


**Merged pull requests:**
