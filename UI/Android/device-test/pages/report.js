// What the pages of the device test have in common: every check adds a line that the test reads.

const results = { passed: 0, failed: 0 };

function report(name, isPassed, detail = "") {
    results[isPassed ? "passed" : "failed"]++;
    const line = document.createElement("p");
    line.className = isPassed ? "passed" : "failed";
    line.textContent = `${isPassed ? "✓" : "✗"} ${name}${detail ? `: ${detail}` : ""}`;
    // What failed comes first, as the test only reads what is on the screen.
    document.getElementById("results")[isPassed ? "append" : "prepend"](line);
}

// Runs each check, which throws or returns false when something does not work, and a text or nothing when it does.
async function runChecks(checks, seconds = 15) {
    for (const [name, check] of Object.entries(checks)) {
        try {
            const timeout = new Promise((_, reject) => setTimeout(() => reject(new Error("took too long")), seconds * 1000));
            const detail = await Promise.race([check(), timeout]);
            report(name, detail !== false, typeof detail === "string" ? detail : "");
        } catch (error) {
            report(name, false, `${error?.name ?? ""} ${error?.message ?? error}`);
        }
    }
    const end = document.createElement("h2");
    end.textContent = `Finished: ${results.passed} passed, ${results.failed} failed`;
    document.getElementById("results").prepend(end);
    window.scrollTo(0, 0);
}

function waitFor(target, type) {
    return new Promise(resolve => target.addEventListener(type, resolve, { once: true }));
}

function wait(milliseconds) {
    return new Promise(resolve => setTimeout(resolve, milliseconds));
}
