# Changelog

## 1.2.0 (not released yet)

### Changed

- **A payment is now sent once.** Before, when Malipopay answered with an error or too late, the SDK sent the same payment up to three more times by itself. Each time could make another payment and put another prompt on the customer's phone. Now every call that creates, sends or changes something is sent once. Lists, searches and status checks are still repeated.
- `retries` no longer applies to payments; nothing to remove from your code. It sets how often a read is repeated, and nothing else. Our old examples showed it on clients that take payments, where every repeat could be a second payment.
- When a payment call gets no answer, the error now says that the payment may exist and that you should check its status by reference before trying again. It is still a `ConnectionException`.

### Guides

- **The payment statuses are the real ones.** A paid payment is `SUCCESSFUL` or `PAID`. The guides said `SUCCESS`, which no payment ever has, so a check for it never saw a paid payment. Look for it in your code.
- **The timeout is in milliseconds.** The guides said seconds. With `.timeout(30)` the SDK waits 30 milliseconds, so check your own setting.
- The configuration examples now use `new MalipopayConfig.Builder()`, which exists. They used `MalipopayConfig.builder()`, which does not.
- The advice to send a payment again after an error, and the example that collected in a loop, are gone. They are replaced by how to look a payment up first.

## 1.1.0

- The brand is spelled Malipopay everywhere.

## 1.0.0

- First release.
