// The policy allows this script, which then does what an attacker would have a page do.
window.ran ??= [];
const injected = document.getElementById("injected");
injected.innerHTML = `<img src="missing" onerror="ran.push('an event handler')"><svg onload="ran.push('an image')"></svg>`;
try {
    eval("ran.push('eval()')");
} catch { }
try {
    new Function("ran.push('a function from text')")();
} catch { }
const script = document.createElement("script");
script.textContent = "ran.push('an injected script')";
document.body.append(script);
const remote = document.createElement("script");
remote.src = `http://127.0.0.1:${location.port}/nosniff.txt`;
document.body.append(remote);
setTimeout(() => parent.postMessage({ ran: window.ran }, "*"), 1500);
