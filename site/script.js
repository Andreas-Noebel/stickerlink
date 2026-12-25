// Without this script, all ways are shown below each other and the videos play
const list = document.querySelector(".tabs");
const tabs = [...list.children];
const panel = (tab) => document.getElementById(tab.getAttribute("aria-controls"));

function select(tab) {
  for (const other of tabs) {
    const selected = other === tab;
    other.setAttribute("aria-selected", selected);
    other.tabIndex = selected ? 0 : -1;
    panel(other).hidden = !selected;
  }
}

list.hidden = false;
list.parentElement.classList.add("tabbed");
for (const [index, tab] of tabs.entries()) {
  panel(tab).setAttribute("role", "tabpanel");
  tab.addEventListener("click", () => select(tab));
  tab.addEventListener("keydown", (event) => {
    const step = { ArrowRight: 1, ArrowLeft: -1 }[event.key];
    if (!step) return;
    const next = tabs[(index + step + tabs.length) % tabs.length];
    select(next);
    next.focus();
  });
}
select(tabs[0]);

const slider = document.querySelector(".slider");
const compare = document.querySelector(".compare");
slider.hidden = false;
slider.firstElementChild.addEventListener("input", (event) => {
  compare.style.setProperty("--split", `${event.target.value}%`);
});

// Who prefers less motion starts the videos on their own
if (matchMedia("(prefers-reduced-motion: reduce)").matches) {
  for (const video of document.querySelectorAll("video")) {
    video.autoplay = false;
    video.pause();
    video.controls = true;
  }
}
