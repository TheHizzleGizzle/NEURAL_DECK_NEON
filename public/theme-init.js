(function () {
  try {
    var raw = localStorage.getItem("neural_deck_ui_prefs_v1");
    if (raw && JSON.parse(raw).theme === "light") {
      document.documentElement.classList.remove("dark");
      var m = document.querySelector('meta[name="theme-color"]');
      if (m) m.setAttribute("content", "#EEF2F8");
    }
  } catch (e) {}
})();
