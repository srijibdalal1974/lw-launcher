(function () {
  const html = document.documentElement;
  const themeBtn = document.getElementById("themeToggleBtn");
  const themeIcon = document.getElementById("themeIcon");

  if (themeBtn && themeIcon) {
    themeBtn.addEventListener("click", function () {
      const next = html.getAttribute("data-theme") === "light" ? "dark" : "light";
      html.setAttribute("data-theme", next);
      themeIcon.textContent = next === "light" ? "🌙" : "☀";
    });
  }

  const shots = [
    {
      src: "assets/screenshots/home.png",
      title: "Material You Home",
      caption: "Standalone At a Glance Weather, Charging Status, Themed Icons & Dock"
    },
    {
      src: "assets/screenshots/resize.png",
      title: "Smart Widget Resizing & Quick Bar",
      caption: "resizeMode-aware 4-edge handles paired with Done, Settings, + Stack & Remove"
    },
    {
      src: "assets/screenshots/widgets.png",
      title: "Liquid Glass Widget Picker",
      caption: "Expandable live previews, cell span badges, Personal/Work tabs & instant search"
    },
    {
      src: "assets/screenshots/drawer.png",
      title: "Liquid Glass App Drawer",
      caption: "Recent & suggested picks, smart category filters & full-color Gemini/Mic/Lens capsule"
    },
    {
      src: "assets/screenshots/customize.png",
      title: "Customization & Wallpapers",
      caption: "Bundled & device wallpaper presets alongside Standard/Work/Evening/Travel snapshots"
    },
    {
      src: "assets/screenshots/settings.png",
      title: "Home Settings (Pixel + Lawnchair Parity)",
      caption: "Live Pixel Clean / Liquid Glass / AMOLED Minimal switcher & fine-tuned controls"
    },
    {
      src: "assets/screenshots/folder.png",
      title: "Morphing Smart Folders",
      caption: "Auto-named folders, smooth open/close morph animations & synchronized Material You icons"
    }
  ];

  let activeIdx = 0;
  const heroImg = document.getElementById("heroShotImg");
  const heroCaption = document.getElementById("heroShotCaption");
  const heroFrame = document.getElementById("heroPhoneFrame");
  const heroZoomBtn = document.getElementById("heroZoomBtn");
  const heroPills = document.querySelectorAll("#heroShotPills .seg-btn");

  function selectHeroShot(idx) {
    if (idx < 0 || idx >= shots.length) return;
    activeIdx = idx;
    const item = shots[idx];
    if (heroImg) {
      heroImg.src = item.src;
      heroImg.alt = item.title;
    }
    if (heroCaption) {
      heroCaption.innerHTML = "<strong>" + item.title + "</strong> &mdash; " + item.caption;
    }
    heroPills.forEach(function (btn, i) {
      btn.classList.toggle("active", i === idx);
    });
  }

  heroPills.forEach(function (btn) {
    btn.addEventListener("click", function () {
      const idx = parseInt(btn.getAttribute("data-shot") || "0", 10);
      selectHeroShot(idx);
    });
  });

  // Lightbox viewer
  const lightbox = document.getElementById("shotLightbox");
  const lbImg = document.getElementById("lbImg");
  const lbCaption = document.getElementById("lbCaption");
  const lbCloseBtn = document.getElementById("lbCloseBtn");
  const lbPrevBtn = document.getElementById("lbPrevBtn");
  const lbNextBtn = document.getElementById("lbNextBtn");

  function openLightbox(idx) {
    if (!lightbox || !lbImg || idx < 0 || idx >= shots.length) return;
    activeIdx = idx;
    const item = shots[idx];
    lbImg.src = item.src;
    lbImg.alt = item.title;
    if (lbCaption) {
      lbCaption.textContent = item.title + " — " + item.caption;
    }
    lightbox.classList.add("open");
    lightbox.setAttribute("aria-hidden", "false");
    document.body.style.overflow = "hidden";
  }

  function closeLightbox() {
    if (!lightbox) return;
    lightbox.classList.remove("open");
    lightbox.setAttribute("aria-hidden", "true");
    document.body.style.overflow = "";
  }

  function stepLightbox(delta) {
    const nextIdx = (activeIdx + delta + shots.length) % shots.length;
    selectHeroShot(Math.min(nextIdx, heroPills.length - 1));
    openLightbox(nextIdx);
  }

  if (heroFrame) {
    heroFrame.addEventListener("click", function () {
      openLightbox(activeIdx);
    });
  }
  if (heroZoomBtn) {
    heroZoomBtn.addEventListener("click", function (e) {
      e.stopPropagation();
      openLightbox(activeIdx);
    });
  }

  document.querySelectorAll(".shot-card").forEach(function (card) {
    const idx = parseInt(card.getAttribute("data-shot-idx") || "0", 10);
    card.addEventListener("click", function () {
      openLightbox(idx);
    });
    card.addEventListener("keydown", function (e) {
      if (e.key === "Enter" || e.key === " ") {
        e.preventDefault();
        openLightbox(idx);
      }
    });
  });

  if (lbCloseBtn) lbCloseBtn.addEventListener("click", closeLightbox);
  if (lbPrevBtn) lbPrevBtn.addEventListener("click", function (e) { e.stopPropagation(); stepLightbox(-1); });
  if (lbNextBtn) lbNextBtn.addEventListener("click", function (e) { e.stopPropagation(); stepLightbox(1); });

  if (lightbox) {
    lightbox.addEventListener("click", function (e) {
      if (e.target === lightbox) closeLightbox();
    });
  }

  document.addEventListener("keydown", function (e) {
    if (!lightbox || !lightbox.classList.contains("open")) return;
    if (e.key === "Escape") closeLightbox();
    else if (e.key === "ArrowLeft") stepLightbox(-1);
    else if (e.key === "ArrowRight") stepLightbox(1);
  });
})();
