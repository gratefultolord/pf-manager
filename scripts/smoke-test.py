#!/usr/bin/env python3
"""Exercise the runnable JAR in two separate JVMs using temporary data."""

import argparse
import csv
import json
from pathlib import Path
import subprocess
import sys
import tempfile

DEFAULT_JAR = Path(__file__).resolve().parents[1] / "target/pf-manager-0.1.0-SNAPSHOT.jar"
PASSWORD = "pf-manager-smoke-only-password"
GUEST_MENU = "=== Personal Finance Manager ==="
ACCOUNT_MENU = "=== Личный кабинет ==="


def require(condition, message):
    if not condition:
        raise RuntimeError(message)


def check_output(output, *expected):
    for text in expected:
        require(text in output, f"Expected output was missing: {text}")


def run_jar(jar, root, commands):
    result = subprocess.run(
        ["java", "-jar", str(jar), "--data-dir", "data"],
        cwd=root,
        input="\n".join(commands) + "\n",
        encoding="utf-8",
        capture_output=True,
        timeout=30,
    )
    output = result.stdout + result.stderr
    require(PASSWORD not in output and "pbkdf2-sha256$" not in output,
            "The application output contained a password or hash")
    require("NoClassDefFoundError" not in output, "A runtime dependency was missing")
    require(result.returncode == 0, f"JAR exited with code {result.returncode}")
    return output


def smoke_test(jar, root):
    first = run_jar(jar, root, [
        "1", "Alice", PASSWORD, PASSWORD, "1", "Bob", PASSWORD, PASSWORD,
        "2", "Alice", PASSWORD,
        "5", "2", "Зарплата", "1", "2", "Еда", "2", "0",
        "1", "1", "5000", "6", "1", "1", "4000", "0", "2", "1", "3200", "3",
        "12", "bob", "500", "да",
        "11", "1", "wallet.json", "2", "wallet.csv", "0", "10",
    ])
    check_output(first, "Баланс: 1800.00", "Перевод выполнен.", "Ваш баланс: 1300.00",
                 "Бюджет «Еда»: Приближение к лимиту", "Работа программы завершена.")
    require(first.count("Файл экспортирован.") == 2, "Both exports must succeed")

    exported = json.loads((root / "wallet.json").read_text(encoding="utf-8"))
    require(exported["format"] == "pf-manager-wallet", "The JSON export has an unexpected format")
    require([entry["amount"] for entry in exported["transactions"]] == [5000, 3200, 500],
            "The JSON export did not contain the expected transactions")
    with (root / "wallet.csv").open(newline="", encoding="utf-8") as file:
        amounts = [row["amount"] for row in csv.DictReader(file) if row["recordType"] == "TRANSACTION"]
    require(amounts == ["5000", "3200", "500"], "The CSV export did not contain the expected transactions")

    data = root / "data"
    current = data / "CURRENT"
    published = current.read_bytes()
    generation = json.loads(published)["currentGeneration"]
    account_file = data / "generations" / generation / "users.json"
    accounts = json.loads(account_file.read_text(encoding="utf-8"))["users"]
    require({account["username"] for account in accounts} == {"alice", "bob"},
            "The published generation did not contain both accounts")

    # The final command is a history read. Closing stdin then exercises EOF in the account menu.
    second = run_jar(jar, root, [
        "2", "alice", PASSWORD, "3", "4", "0",
        "2", "bob", PASSWORD, "3", "4",
    ])
    check_output(second, GUEST_MENU, ACCOUNT_MENU, "Баланс: 1300.00", "Баланс: 500.00",
                 "Доход | Зарплата | 5000.00", "Расход | Еда | 3200.00",
                 "Расход | Исходящие переводы | 500.00", "Доход | Входящие переводы | 500.00",
                 "Работа программы завершена.")
    require(second.index(GUEST_MENU) < second.index(ACCOUNT_MENU), "Restart must begin in the guest menu")
    require(second.count("Вы вошли в аккаунт.") == 2, "Both accounts must allow login after restart")
    require(all(account["passwordHash"] not in first + second for account in accounts),
            "An actual stored hash appeared in the output")
    require(current.read_bytes() == published, "Read-only commands changed CURRENT")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jar", type=Path, nargs="?", default=DEFAULT_JAR)
    jar = parser.parse_args().jar.resolve()

    try:
        require(jar.is_file(), f"Runnable JAR not found: {jar}")
        with tempfile.TemporaryDirectory(prefix="pf-manager-smoke-") as directory:
            smoke_test(jar, Path(directory))
    except (OSError, RuntimeError, subprocess.TimeoutExpired, ValueError, KeyError) as error:
        print(f"Smoke test failed: {error}", file=sys.stderr)
        return 1
    print("Smoke test passed in two JVMs. Alice: 1300.00, Bob: 500.00, CURRENT unchanged on reads.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
