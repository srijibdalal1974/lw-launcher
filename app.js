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

  // Real on-device captures from Pixel 11 Pro XL (Android 17 / API 37) running LW Launcher v6.0
  const shots = [
    {
      src: "assets/screenshots/v60_home.png",
      tag: "Home Workspace",
      category: "home",
      title: "Material You Home & At a Glance",
      caption: "Weather & charging chips, uniform Home/Dock icon sizing, 10-minute media pin expiry, and Liquid Glass iOS Search bar.",
      pins: [
        { x: 24, y: 11, label: "At a Glance", text: "Date, Open-Meteo weather, charging, timers, DND & 10-min expiring media pin." },
        { x: 50, y: 24, label: "Uniform Icons", text: "Matched Home & Dock icon sizing with a live 70%–130% Home icon size slider." },
        { x: 50, y: 92, label: "Liquid Glass Pill", text: "GPU AGSL optical glass bar with vibrancy boost, rim highlights & edge refraction." }
      ]
    },
    {
      src: "assets/screenshots/v60_popup.png",
      tag: "Long-Press Popup",
      category: "home",
      title: "Instant Glass App Menu",
      caption: "Opens immediately while holding with haptic feedback and dismisses on drag—featuring Install in Private, Lock app & shortcuts.",
      pins: [
        { x: 56, y: 46, label: "Quick Actions", text: "App info, Widgets, shortcuts & clean ic_tune settings icon—no misplaced sparkles." },
        { x: 50, y: 57, label: "Install in Private", text: "Immediately removes the app from Home, Dock, Folders & App Drawer." },
        { x: 50, y: 69, label: "App Shortcuts", text: "Dynamic Android shortcuts rendered inside the translucent Liquid Glass iOS card." }
      ]
    },
    {
      src: "assets/screenshots/v60_drawer.png",
      tag: "App Drawer",
      category: "drawer",
      title: "Frame-Paced Liquid Glass Drawer",
      caption: "OnPreDrawListener + overlapping-region culling keeps the Search bar crystal-clear while icons bend & glow behind it.",
      pins: [
        { x: 50, y: 10, label: "Live Glass Search", text: "Real-time GPU AGSL refraction over scrolling rows with dirty-region gating." },
        { x: 38, y: 36, label: "Pixel-Matched Grid", text: "3/4/5 columns, 70%–130% icon size slider, corner roundness & themed icons." },
        { x: 96, y: 52, label: "Fast Scroller", text: "Smooth alphabetical scrubbing across your full installed app catalog." }
      ]
    },
    {
      src: "assets/screenshots/v60_private_space.png",
      tag: "Private Space",
      category: "drawer",
      title: "Bottom-of-Drawer Private Space",
      caption: "Protected by biometric, screen lock, or Launcher PIN. Privating an app hides it everywhere—including Home, Dock & Folders.",
      pins: [
        { x: 50, y: 92, label: "Private Vault", text: "Matches Pixel Launcher's bottom-of-drawer card with auto-lock & hide-when-locked options." }
      ]
    },
    {
      src: "assets/screenshots/v60_widgets.png",
      tag: "Widget Picker",
      category: "widgets",
      title: "Featured & Browse Widget Picker",
      caption: "Smoother full-screen glass sheet with live search, Essentials, cell span badges, previews & floating Featured/Browse pill.",
      pins: [
        { x: 42, y: 18, label: "Widget Search", text: "Live glass search field over scrolling preview cards." },
        { x: 72, y: 44, label: "Live Previews", text: "Tap to add or drag straight to your Home page with smart reflow." },
        { x: 50, y: 92, label: "Featured / Browse", text: "Floating glass tab switcher refracting the search pill underneath." }
      ]
    },
    {
      src: "assets/screenshots/v60_settings_other.png",
      tag: "Surface Engine",
      category: "settings",
      title: "4 Live Material Surface Themes",
      caption: "Switch between Pixel Clean, Pixel Blur, Liquid Glass iOS (AGSL GPU), and AMOLED with a live frost density slider & Focus Profiles.",
      pins: [
        { x: 62, y: 31, label: "Liquid Glass iOS", text: "Active API 33+ AGSL shader with dome magnification, dispersion & API 30–32 fallback." },
        { x: 50, y: 44, label: "Density Slider", text: "Fine-tune frost & lens blur strength live across drawer, menus & settings." },
        { x: 50, y: 58, label: "Focus Profiles", text: "Switch layouts instantly between Standard, Work, Evening & Travel." }
      ]
    },
    {
      src: "assets/screenshots/v60_customize.png",
      tag: "Customization",
      category: "home",
      title: "Wallpapers & Quick Menu",
      caption: "Glass customization sheet with bundled scenic wallpapers, system Wallpaper & style shortcut, Widgets, Apps list & Home settings.",
      pins: [
        { x: 45, y: 49, label: "Wallpaper Strip", text: "Apply bundled landscapes or sync system wallpaper tones live." },
        { x: 48, y: 69, label: "Quick Launcher Menu", text: "One-tap access to Wallpaper & style, Widgets, Apps list & Home settings." }
      ]
    },
    {
      src: "assets/screenshots/v60_settings.png",
      tag: "Home Settings",
      category: "settings",
      title: "Full-Screen Home Settings",
      caption: "Pixel-style full-screen settings cards rendered over live Liquid Glass iOS with notification dots, At a Glance & search controls.",
      pins: [
        { x: 50, y: 26, label: "At a Glance & Dots", text: "Toggle notification dots, live context chips & icon placement rules." },
        { x: 50, y: 62, label: "Search & Suggestions", text: "Configure predictions, web suggestions, Gemini/Voice/Lens & blocked apps." }
      ]
    },
    {
      src: "assets/screenshots/v60_settings_more.png",
      tag: "Updates & More",
      category: "settings",
      title: "Dock, Folders, Gestures & Auto-Updater",
      caption: "Dedicated screens for Home, Dock, App Drawer, Folders, Search, Gestures, JSON Backup, and built-in GitHub Updates (v6.0).",
      pins: [
        { x: 50, y: 75, label: "About & Auto-Update", text: "Built-in GitHub Releases checker with What's New dialog & SHA-256 verification." },
        { x: 50, y: 90, label: "Other Settings", text: "Surface themes, Focus Profiles, advanced widgets, Discover mode & JSON backup." }
      ]
    },
    {
      src: "assets/screenshots/v60_resize.png",
      tag: "Widget Resize",
      category: "widgets",
      title: "resizeMode-Aware Widget Resizing",
      caption: "4-edge resize handles with ACTION_CANCEL restore and fixed page reflow that packs displaced apps neatly onto the next page.",
      pins: [
        { x: 74, y: 31, label: "Edge Handles", text: "Respects horizontal/vertical resizeMode axes with haptic snap ticks." },
        { x: 72, y: 26, label: "Quick Action Bar", text: "Instant Remove and Done controls; ACTION_CANCEL restores original bounds." }
      ]
    }
  ];

  // State
  let activeIdx = 0;
  let pinsEnabled = true;
  let tourTimer = null;
  let pointerStartX = null;
  let activeFilter = "all";

  const heroImg = document.getElementById("heroShotImg");
  const heroCaption = document.getElementById("heroShotCaption");
  const heroFrame = document.getElementById("heroPhoneFrame");
  const phoneGlint = document.getElementById("phoneGlint");
  const heroZoomBtn = document.getElementById("heroZoomBtn");
  const heroCounterChip = document.getElementById("heroCounterChip");
  const heroPrevBtn = document.getElementById("heroPrevBtn");
  const heroNextBtn = document.getElementById("heroNextBtn");
  const heroPills = document.querySelectorAll("#heroShotPills .seg-btn");
  const hotspotLayer = document.getElementById("hotspotLayer");
  const hotspotTooltip = document.getElementById("hotspotTooltip");
  const togglePinsBtn = document.getElementById("togglePinsBtn");
  const toggleTourBtn = document.getElementById("toggleTourBtn");

  let activePinLabel = null;
  let pinLockedOpen = false;

  function hideTooltip() {
    activePinLabel = null;
    pinLockedOpen = false;
    if (hotspotTooltip) {
      hotspotTooltip.classList.remove("visible");
      hotspotTooltip.textContent = "";
    }
  }

  function showTooltip(pin, locked) {
    if (!hotspotTooltip || !pin) return;
    activePinLabel = pin.label;
    if (locked !== undefined) pinLockedOpen = locked;
    hotspotTooltip.innerHTML = "<strong>" + pin.label + "</strong><span>" + pin.text + "</span>";
    // Keep tooltip safely inside upper or lower half away from clicked pin
    hotspotTooltip.classList.toggle("at-top", pin.y > 58);
    hotspotTooltip.classList.add("visible");
  }

  function renderHotspots(item) {
    if (!hotspotLayer) return;
    hotspotLayer.innerHTML = "";
    hideTooltip();
    if (!pinsEnabled || !item.pins || !item.pins.length) return;

    item.pins.forEach(function (pin, i) {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "hotspot-pin";
      btn.style.left = pin.x + "%";
      btn.style.top = pin.y + "%";
      btn.setAttribute("aria-label", pin.label + ": " + pin.text);
      btn.innerHTML = "<span>" + (i + 1) + "</span>";
      btn.addEventListener("mouseenter", function () {
        if (!pinLockedOpen) showTooltip(pin, false);
      });
      btn.addEventListener("focus", function () {
        if (!pinLockedOpen) showTooltip(pin, false);
      });
      btn.addEventListener("mouseleave", function () {
        if (!pinLockedOpen) hideTooltip();
      });
      btn.addEventListener("click", function (e) {
        e.stopPropagation();
        if (pinLockedOpen && activePinLabel === pin.label) {
          hideTooltip();
        } else {
          showTooltip(pin, true);
        }
      });
      hotspotLayer.appendChild(btn);
    });
  }

  function selectHeroShot(idx) {
    const nextIdx = (idx + shots.length) % shots.length;
    activeIdx = nextIdx;
    const item = shots[nextIdx];

    if (heroImg) {
      heroImg.classList.add("swapping");
      window.setTimeout(function () {
        heroImg.src = item.src;
        heroImg.alt = item.title;
        heroImg.classList.remove("swapping");
      }, 110);
    }
    if (heroCaption) {
      heroCaption.innerHTML = "<strong>" + item.title + "</strong> &mdash; " + item.caption;
    }
    if (heroCounterChip) {
      heroCounterChip.textContent = (nextIdx + 1) + " / " + shots.length;
    }
    heroPills.forEach(function (btn) {
      const bIdx = parseInt(btn.getAttribute("data-shot") || "-1", 10);
      btn.classList.toggle("active", bIdx === nextIdx);
    });
    renderHotspots(item);
  }

  heroPills.forEach(function (btn) {
    btn.addEventListener("click", function () {
      stopTour();
      const idx = parseInt(btn.getAttribute("data-shot") || "0", 10);
      selectHeroShot(idx);
    });
  });

  if (heroPrevBtn) heroPrevBtn.addEventListener("click", function () { stopTour(); selectHeroShot(activeIdx - 1); });
  if (heroNextBtn) heroNextBtn.addEventListener("click", function () { stopTour(); selectHeroShot(activeIdx + 1); });

  function startTour() {
    if (tourTimer) return;
    if (toggleTourBtn) {
      toggleTourBtn.classList.add("active");
      toggleTourBtn.setAttribute("aria-pressed", "true");
      toggleTourBtn.textContent = "❚❚ Pause";
    }
    tourTimer = window.setInterval(function () {
      selectHeroShot(activeIdx + 1);
    }, 3600);
  }

  function stopTour() {
    if (!tourTimer) return;
    window.clearInterval(tourTimer);
    tourTimer = null;
    if (toggleTourBtn) {
      toggleTourBtn.classList.remove("active");
      toggleTourBtn.setAttribute("aria-pressed", "false");
      toggleTourBtn.textContent = "▶ Tour";
    }
  }

  if (toggleTourBtn) {
    toggleTourBtn.addEventListener("click", function () {
      if (tourTimer) stopTour();
      else startTour();
    });
  }

  if (togglePinsBtn) {
    togglePinsBtn.addEventListener("click", function () {
      pinsEnabled = !pinsEnabled;
      togglePinsBtn.classList.toggle("active", pinsEnabled);
      togglePinsBtn.setAttribute("aria-pressed", String(pinsEnabled));
      togglePinsBtn.textContent = pinsEnabled ? "● Pins" : "○ Pins";
      renderHotspots(shots[activeIdx]);
    });
  }

  // Subtle 3D tilt + specular glass glint following pointer
  const reduceMotion = window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  if (heroFrame && !reduceMotion) {
    heroFrame.addEventListener("pointermove", function (e) {
      const r = heroFrame.getBoundingClientRect();
      const px = (e.clientX - r.left) / r.width;
      const py = (e.clientY - r.top) / r.height;
      const rotY = (px - 0.5) * 10;
      const rotX = (0.5 - py) * 8;
      heroFrame.style.transform = "perspective(900px) rotateX(" + rotX.toFixed(2) + "deg) rotateY(" + rotY.toFixed(2) + "deg)";
      if (phoneGlint) {
        phoneGlint.style.opacity = "1";
        phoneGlint.style.background =
          "radial-gradient(circle at " + (px * 100).toFixed(1) + "% " + (py * 100).toFixed(1) +
          "%, rgba(255,255,255,0.20), rgba(255,255,255,0.0) 58%)";
      }
    });
    heroFrame.addEventListener("pointerleave", function () {
      heroFrame.style.transform = "";
      if (phoneGlint) phoneGlint.style.opacity = "0";
      hideTooltip();
    });
  }

  // Swipe inside hero phone frame
  if (heroFrame) {
    heroFrame.addEventListener("pointerdown", function (e) {
      if (e.target.closest(".hotspot-pin") || e.target.closest(".zoom-chip")) return;
      pointerStartX = e.clientX;
    });
    heroFrame.addEventListener("pointerup", function (e) {
      if (e.target.closest(".hotspot-pin") || e.target.closest(".zoom-chip")) {
        pointerStartX = null;
        return;
      }
      if (pointerStartX !== null) {
        const dx = e.clientX - pointerStartX;
        pointerStartX = null;
        if (Math.abs(dx) > 42) {
          stopTour();
          selectHeroShot(dx < 0 ? activeIdx + 1 : activeIdx - 1);
          return;
        }
      }
      openLightbox(activeIdx);
    });
    heroFrame.addEventListener("keydown", function (e) {
      if (e.key === "ArrowLeft") { stopTour(); selectHeroShot(activeIdx - 1); }
      else if (e.key === "ArrowRight") { stopTour(); selectHeroShot(activeIdx + 1); }
      else if (e.key === "Enter" || e.key === " ") { e.preventDefault(); openLightbox(activeIdx); }
    });
  }

  if (heroZoomBtn) {
    heroZoomBtn.addEventListener("click", function (e) {
      e.stopPropagation();
      openLightbox(activeIdx);
    });
  }

  // Render filterable gallery dynamically
  const gallery = document.getElementById("screenshotsGallery");
  const filterBtns = document.querySelectorAll("#galleryFilters .filter-chip");

  function renderGallery() {
    if (!gallery) return;
    gallery.innerHTML = "";
    shots.forEach(function (item, idx) {
      if (activeFilter !== "all" && item.category !== activeFilter) return;
      const card = document.createElement("article");
      card.className = "shot-card";
      card.tabIndex = 0;
      card.setAttribute("role", "button");
      const pinCount = item.pins ? item.pins.length : 0;
      const pinText = pinCount === 1 ? "1 pin" : pinCount + " pins";
      card.innerHTML =
        '<div class="shot-media">' +
          '<img src="' + item.src + '" alt="' + item.title + '" loading="lazy" />' +
          '<span class="card-pin-badge">' + pinText + '</span>' +
        '</div>' +
        '<div class="shot-info">' +
          '<span class="shot-tag">' + item.tag + '</span>' +
          '<h3>' + item.title + '</h3>' +
          '<p>' + item.caption + '</p>' +
        '</div>';
      card.addEventListener("click", function () {
        selectHeroShot(idx);
        openLightbox(idx);
      });
      card.addEventListener("keydown", function (e) {
        if (e.key === "Enter" || e.key === " ") {
          e.preventDefault();
          selectHeroShot(idx);
          openLightbox(idx);
        }
      });
      gallery.appendChild(card);
    });
  }

  filterBtns.forEach(function (btn) {
    btn.addEventListener("click", function () {
      activeFilter = btn.getAttribute("data-filter") || "all";
      filterBtns.forEach(function (b) {
        const isOn = b === btn;
        b.classList.toggle("active", isOn);
        b.setAttribute("aria-selected", String(isOn));
      });
      renderGallery();
    });
  });

  // Lightbox with thumbnail strip, counter, zoom toggle, keyboard & swipe
  const lightbox = document.getElementById("shotLightbox");
  const lbImg = document.getElementById("lbImg");
  const lbImgWrap = document.getElementById("lbImgWrap");
  const lbCaption = document.getElementById("lbCaption");
  const lbCounter = document.getElementById("lbCounter");
  const lbThumbs = document.getElementById("lbThumbs");
  const lbZoomToggle = document.getElementById("lbZoomToggle");
  const lbCloseBtn = document.getElementById("lbCloseBtn");
  const lbPrevBtn = document.getElementById("lbPrevBtn");
  const lbNextBtn = document.getElementById("lbNextBtn");
  let lbZoomed = false;
  let lbTouchStartX = null;

  function setLbZoom(on) {
    lbZoomed = on;
    if (lbImgWrap) lbImgWrap.classList.toggle("zoomed", lbZoomed);
    if (lbZoomToggle) {
      lbZoomToggle.setAttribute("aria-pressed", String(lbZoomed));
      lbZoomToggle.textContent = lbZoomed ? "− Fit" : "🔍 Zoom";
    }
  }

  function renderLbThumbs() {
    if (!lbThumbs) return;
    lbThumbs.innerHTML = "";
    shots.forEach(function (item, idx) {
      const tb = document.createElement("button");
      tb.type = "button";
      tb.className = "lb-thumb" + (idx === activeIdx ? " active" : "");
      tb.setAttribute("aria-label", "View " + item.title);
      tb.innerHTML = '<img src="' + item.src + '" alt="" loading="lazy" />';
      tb.addEventListener("click", function (e) {
        e.stopPropagation();
        openLightbox(idx);
      });
      lbThumbs.appendChild(tb);
    });
  }

  function openLightbox(idx) {
    if (!lightbox || !lbImg) return;
    const nextIdx = (idx + shots.length) % shots.length;
    activeIdx = nextIdx;
    const item = shots[nextIdx];
    stopTour();
    setLbZoom(false);
    lbImg.src = item.src;
    lbImg.alt = item.title;
    if (lbCaption) lbCaption.textContent = item.title + " — " + item.caption;
    if (lbCounter) lbCounter.textContent = (nextIdx + 1) + " / " + shots.length;
    renderLbThumbs();
    lightbox.classList.add("open");
    lightbox.setAttribute("aria-hidden", "false");
    document.body.style.overflow = "hidden";
  }

  function closeLightbox() {
    if (!lightbox) return;
    setLbZoom(false);
    lightbox.classList.remove("open");
    lightbox.setAttribute("aria-hidden", "true");
    document.body.style.overflow = "";
  }

  function stepLightbox(delta) {
    const nextIdx = (activeIdx + delta + shots.length) % shots.length;
    selectHeroShot(nextIdx);
    openLightbox(nextIdx);
  }

  if (lbZoomToggle) {
    lbZoomToggle.addEventListener("click", function (e) {
      e.stopPropagation();
      setLbZoom(!lbZoomed);
    });
  }
  if (lbImg) {
    lbImg.addEventListener("click", function (e) {
      e.stopPropagation();
      setLbZoom(!lbZoomed);
    });
  }
  if (lbCloseBtn) lbCloseBtn.addEventListener("click", closeLightbox);
  if (lbPrevBtn) lbPrevBtn.addEventListener("click", function (e) { e.stopPropagation(); stepLightbox(-1); });
  if (lbNextBtn) lbNextBtn.addEventListener("click", function (e) { e.stopPropagation(); stepLightbox(1); });

  if (lightbox) {
    lightbox.addEventListener("click", function (e) {
      if (e.target === lightbox) closeLightbox();
    });
    lightbox.addEventListener("touchstart", function (e) {
      if (!lbZoomed && e.touches && e.touches.length === 1) lbTouchStartX = e.touches[0].clientX;
    }, { passive: true });
    lightbox.addEventListener("touchend", function (e) {
      if (lbTouchStartX === null || lbZoomed) return;
      const dx = e.changedTouches[0].clientX - lbTouchStartX;
      lbTouchStartX = null;
      if (Math.abs(dx) > 48) stepLightbox(dx < 0 ? 1 : -1);
    }, { passive: true });
  }

  document.addEventListener("keydown", function (e) {
    if (!lightbox || !lightbox.classList.contains("open")) return;
    if (e.key === "Escape") closeLightbox();
    else if (e.key === "ArrowLeft") stepLightbox(-1);
    else if (e.key === "ArrowRight") stepLightbox(1);
    else if (e.key === "z" || e.key === "Z") setLbZoom(!lbZoomed);
  });

  // One-click SHA-256 copy buttons
  document.querySelectorAll(".copy-sha-btn").forEach(function (btn) {
    btn.addEventListener("click", function () {
      const id = btn.getAttribute("data-copy-target");
      const el = id ? document.getElementById(id) : null;
      if (!el || !navigator.clipboard) return;
      navigator.clipboard.writeText(el.textContent.trim()).then(function () {
        const prev = btn.textContent;
        btn.textContent = "Copied!";
        btn.classList.add("copied");
        window.setTimeout(function () {
          btn.textContent = prev;
          btn.classList.remove("copied");
        }, 1600);
      });
    });
  });

  // Initial render
  renderHotspots(shots[0]);
  renderGallery();
})();
