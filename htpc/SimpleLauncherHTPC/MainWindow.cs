using System;
using System.Collections.Generic;
using System.Linq;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using System.Windows.Interop;
using System.Windows.Media;
using System.Windows.Media.Animation;
using System.Windows.Media.Effects;
using System.Windows.Media.Imaging;
using System.Windows.Shapes;
using System.Windows.Threading;

namespace SimpleLauncherHTPC
{
    /// <summary>A screen: Home, App Selection, Settings and so on. Build() lays it out again from the settings.</summary>
    public abstract class View : Grid
    {
        public MainWindow Host;
        /// <summary>Show the background photo behind this screen (the home screen does).</summary>
        public virtual bool UsesPhoto => false;
        public abstract void Build();
        /// <summary>Back pressed: return true if the screen dealt with it itself.</summary>
        public virtual bool Back() => false;
        public virtual void Shown() { }
        public virtual void Hidden() { }
        /// <summary>What to highlight when the screen opens. Null: the first thing on it.</summary>
        public virtual IInputElement FirstFocus => null;
        /// <summary>
        /// Moving off the edge of this screen's scrolling area, with nothing further that way inside it:
        /// where to go instead. Null: the nearest thing that way on the screen (or stay put).
        /// </summary>
        public virtual IInputElement Escape(FrameworkElement from, FocusNavigationDirection dir) => null;
    }

    public class MainWindow : Window
    {
        const int Width0 = 1280, Height0 = 720;

        readonly Grid root = new Grid();
        readonly Grid photoLayer = new Grid { Visibility = Visibility.Collapsed };
        readonly Image photo = new Image { Stretch = Stretch.UniformToFill };
        readonly Image photoBlur = new Image { Stretch = Stretch.UniformToFill };
        readonly Rectangle dim = new Rectangle { Fill = Brushes.Black };
        readonly Grid stage = new Grid { Width = Width0, Height = Height0 };
        readonly Grid overlayHost = new Grid { Visibility = Visibility.Collapsed };
        readonly Grid overlay = new Grid { Width = Width0, Height = Height0 };
        readonly Border toast;
        readonly TextBlock toastText;
        readonly List<View> stack = new List<View>();
        readonly Gamepad pad = new Gamepad();
        readonly DispatcherTimer watcher = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(800) };
        Action overlayClosed;
        bool desktopMode;
        DateTime launchedAt = DateTime.MinValue;
        IntPtr hwnd;
        Point lastMouse = new Point(-100, -100);
        FrameworkElement navFrom, navTo;
        FocusNavigationDirection navDir;

        public View Current => stack.Count > 0 ? stack[stack.Count - 1] : null;
        public bool OverlayOpen => overlayHost.Visibility == Visibility.Visible;

        public MainWindow()
        {
            Title = "SimpleLauncher";
            try
            {
                Icon = BitmapFrame.Create(new Uri("pack://application:,,,/Assets/icon.ico"));
            }
            catch
            {
            }
            FontFamily = Ui.Font;
            UseLayoutRounding = true;
            TextOptions.SetTextFormattingMode(this, TextFormattingMode.Ideal);

            photoLayer.Children.Add(photoBlur);
            photoLayer.Children.Add(photo);
            photoLayer.Children.Add(dim);
            root.Children.Add(photoLayer);

            toastText = Ui.T("", 15, Colors.White);
            toast = new Border
            {
                Background = Ui.B(Ui.A(0x1E2430, 0.96)),
                CornerRadius = new CornerRadius(20),
                Padding = new Thickness(20, 10, 20, 11),
                Child = toastText,
                HorizontalAlignment = HorizontalAlignment.Center,
                VerticalAlignment = VerticalAlignment.Bottom,
                Margin = new Thickness(0, 0, 0, 34),
                Opacity = 0,
                IsHitTestVisible = false
            };
            var ui = new Grid { Width = Width0, Height = Height0 };
            ui.Children.Add(stage);
            ui.Children.Add(toast);
            root.Children.Add(new Viewbox { Stretch = Stretch.Uniform, Child = ui });

            overlayHost.Children.Add(new Rectangle { Fill = Ui.B(Ui.A(0x05070B, 0.72)) });
            overlayHost.Children.Add(new Viewbox { Stretch = Stretch.Uniform, Child = overlay });
            overlayHost.MouseDown += (s, e) =>
            {
                if (e.OriginalSource is Rectangle) CloseOverlay();
            };
            root.Children.Add(overlayHost);
            Content = root;

            ApplyWindowMode();
            ApplyBackground();

            PreviewKeyDown += OnKey;
            // Keys, a remote or a controller hide the pointer; moving the mouse brings it back.
            PreviewMouseMove += (s, e) =>
            {
                var p = e.GetPosition(this);
                if (Clickable.KeysMode && (Math.Abs(p.X - lastMouse.X) > 3 || Math.Abs(p.Y - lastMouse.Y) > 3)) KeysMode(false);
                lastMouse = p;
            };
            PreviewMouseDown += (s, e) =>
            {
                if (e.ChangedButton == MouseButton.XButton1)
                {
                    e.Handled = true;
                    GoBack();
                }
            };
            Activated += (s, e) =>
            {
                desktopMode = false;
                pad.Active = true;
                // Back from an app: Recently used and Continue Watching may have changed.
                if (Current is HomeView home && !OverlayOpen)
                {
                    if (Settings.Current.ShowRecent) Refresh();
                    if (Settings.Current.ContinueWatching) home.RefreshWatching();
                }
            };
            Deactivated += (s, e) => pad.Active = false;

            pad.Move += d =>
            {
                KeysMode(true);
                Navigate(d);
            };
            pad.Select += () =>
            {
                KeysMode(true);
                (Keyboard.FocusedElement as Clickable)?.Click();
            };
            pad.GoBack += GoBack;
            pad.Options += () =>
            {
                if (Keyboard.FocusedElement is Clickable c && c.HasMenu) c.Menu();
            };
            pad.ComeBack += () => BringBack(true);

            watcher.Tick += (s, e) => Watch();
            watcher.Start();

            Loaded += (s, e) =>
            {
                if (Settings.Current.SetupDone)
                {
                    Replace(new HomeView());
                    // Just updated to a new build: say what's new, once.
                    if (WhatsNewView.Due) Go(new WhatsNewView());
                }
                else Replace(new SetupView());
                StartupWork();
            };
        }

        async void StartupWork()
        {
            await Catalog.ScanAsync();
            if (!Settings.Current.SetupDone && Current is SetupView) Refresh();
            // The home screen made it: console mode's safety net can relax.
            await System.Threading.Tasks.Task.Delay(10000);
            if (Settings.Current.FailedStarts != 0)
            {
                Settings.Current.FailedStarts = 0;
                Settings.Save();
            }
        }

        protected override void OnSourceInitialized(EventArgs e)
        {
            base.OnSourceInitialized(e);
            hwnd = new WindowInteropHelper(this).Handle;
            HwndSource.FromHwnd(hwnd)?.AddHook(WndProc);
            Native.RegisterHotKey(hwnd, 1, Native.MOD_CONTROL | Native.MOD_ALT | Native.MOD_NOREPEAT, Native.VK_HOME);
        }

        protected override void OnClosed(EventArgs e)
        {
            Native.UnregisterHotKey(hwnd, 1);
            base.OnClosed(e);
        }

        IntPtr WndProc(IntPtr h, int msg, IntPtr wParam, IntPtr lParam, ref bool handled)
        {
            if (msg == Native.WM_HOTKEY && wParam.ToInt32() == 1)
            {
                handled = true;
                BringBack(true);
            }
            return IntPtr.Zero;
        }

        // ------------------------------------------------------------------ window and background

        public void ApplyWindowMode()
        {
            if (Settings.Current.FullScreen)
            {
                WindowState = WindowState.Normal;
                WindowStyle = WindowStyle.None;
                ResizeMode = ResizeMode.NoResize;
                WindowState = WindowState.Maximized;
            }
            else
            {
                WindowStyle = WindowStyle.SingleBorderWindow;
                ResizeMode = ResizeMode.CanResize;
                WindowState = WindowState.Normal;
                Width = 1280;
                Height = 760;
                WindowStartupLocation = WindowStartupLocation.CenterScreen;
            }
        }

        public void ApplyBackground()
        {
            var s = Settings.Current;
            Background = Ui.B(Ui.BgColour);
            string path = s.BgMode == "photo" ? s.BgPhoto : s.BgMode == "wallpaper" ? WindowsIntegration.WallpaperPath() : null;
            var bmp = path != null ? Ui.Bitmap(path, 2560) : null;
            photo.Source = bmp;
            photoBlur.Source = bmp;
            bool fit = s.Fit != 0;
            photo.Stretch = fit ? Stretch.Uniform : Stretch.UniformToFill;
            photoBlur.Visibility = s.Fit == 1 && bmp != null ? Visibility.Visible : Visibility.Collapsed;
            photoBlur.Effect = new BlurEffect { Radius = 60 };
            dim.Opacity = Ui.DimLevels[Ui.Clamp(s.Dim, Ui.DimLevels.Length)] + (s.Fit == 1 ? 0.1 : 0);
            UpdatePhotoVisibility();
        }

        void UpdatePhotoVisibility()
        {
            bool show = Current != null && Current.UsesPhoto && photo.Source != null;
            photoLayer.Visibility = show ? Visibility.Visible : Visibility.Collapsed;
        }

        // ------------------------------------------------------------------ moving between screens

        public void Go(View v)
        {
            Current?.Hidden();
            stack.Add(v);
            Present(v, true);
        }

        public void Replace(View v)
        {
            Current?.Hidden();
            stack.Clear();
            stack.Add(v);
            Present(v, true);
        }

        public void GoHome()
        {
            CloseOverlay();
            if (!Settings.Current.SetupDone) return;
            if (stack.Count == 1 && Current is HomeView) return;
            Replace(new HomeView());
        }

        public void GoBack()
        {
            // Changing a slider or choice: Back just stops changing it.
            if (!OverlayOpen && Keyboard.FocusedElement is Clickable engaged && engaged.Engaged)
            {
                engaged.SetEngaged(false);
                return;
            }
            if (OverlayOpen)
            {
                CloseOverlay();
                return;
            }
            if (Current != null && Current.Back()) return;
            if (stack.Count <= 1) return;
            Current.Hidden();
            stack.RemoveAt(stack.Count - 1);
            Present(Current, true);
        }

        /// <summary>Lays the current screen out again, keeping the highlight where it was.</summary>
        public void Refresh(string focusTag = null)
        {
            if (Current == null) return;
            string tag = focusTag ?? (Keyboard.FocusedElement as FrameworkElement)?.Tag as string;
            // Still changing a slider or choice that laid the screen out again: carry on changing it.
            bool engaged = focusTag == null && Keyboard.FocusedElement is Clickable c && c.Engaged;
            Present(Current, false, tag, engaged);
        }

        void Present(View v, bool animate, string focusTag = null, bool engaged = false)
        {
            v.Host = this;
            v.Children.Clear();
            v.RowDefinitions.Clear();
            v.ColumnDefinitions.Clear();
            v.Build();
            if (stage.Children.Count != 1 || stage.Children[0] != v)
            {
                stage.Children.Clear();
                stage.Children.Add(v);
            }
            UpdatePhotoVisibility();
            if (animate)
            {
                v.Opacity = 0;
                var tt = new TranslateTransform(0, 14);
                v.RenderTransform = tt;
                var ease = new CubicEase { EasingMode = EasingMode.EaseOut };
                v.BeginAnimation(OpacityProperty, new DoubleAnimation(0, 1, TimeSpan.FromMilliseconds(220)) { EasingFunction = ease });
                tt.BeginAnimation(TranslateTransform.YProperty, new DoubleAnimation(14, 0, TimeSpan.FromMilliseconds(260)) { EasingFunction = ease });
                v.Shown();
            }
            Dispatcher.BeginInvoke(new Action(() =>
            {
                if (OverlayOpen) return;
                var target = focusTag != null ? FindTag(v, focusTag) : null;
                if (target != null)
                {
                    target.Focus();
                    if (engaged && target is Clickable tc && tc.NeedsEngage) tc.SetEngaged(true);
                    if (target is TextBox tb) tb.CaretIndex = tb.Text.Length;
                }
                else FocusFirst();
            }), DispatcherPriority.Loaded);
        }

        public void FocusFirst()
        {
            var v = Current;
            if (v == null) return;
            if (v.FirstFocus is IInputElement f && f.Focusable)
            {
                Keyboard.Focus(f);
                return;
            }
            var first = Descendants(v).OfType<Clickable>().FirstOrDefault(c => c.IsVisible && c.IsEnabled);
            if (first != null) first.Focus();
        }

        public static UIElement FindTag(DependencyObject parent, string tag) =>
            Descendants(parent).OfType<FrameworkElement>().FirstOrDefault(f => tag.Equals(f.Tag as string) && f.Focusable && f.IsVisible);

        public static IEnumerable<DependencyObject> Descendants(DependencyObject parent)
        {
            foreach (object child in LogicalTreeHelper.GetChildren(parent))
            {
                if (child is DependencyObject d)
                {
                    yield return d;
                    foreach (var dd in Descendants(d)) yield return dd;
                }
            }
        }

        // ------------------------------------------------------------------ keyboard, remote and controller

        void OnKey(object sender, KeyEventArgs e)
        {
            var focused = Keyboard.FocusedElement as DependencyObject;
            bool inText = focused is TextBox;
            if (!inText && e.Key != Key.LeftCtrl && e.Key != Key.RightCtrl && e.Key != Key.LeftAlt && e.Key != Key.System) KeysMode(true);
            switch (e.Key)
            {
                case Key.Escape:
                case Key.BrowserBack:
                    e.Handled = true;
                    GoBack();
                    return;
                case Key.BrowserHome:
                    e.Handled = true;
                    GoHome();
                    return;
                case Key.Back:
                    if (!inText)
                    {
                        e.Handled = true;
                        GoBack();
                    }
                    return;
                case Key.Enter:
                    if (inText)
                    {
                        e.Handled = true;
                        Navigate(FocusNavigationDirection.Down);
                    }
                    return;
                case Key.Left:
                case Key.Right:
                    if (inText) return;
                    e.Handled = true;
                    Navigate(e.Key == Key.Left ? FocusNavigationDirection.Left : FocusNavigationDirection.Right);
                    return;
                case Key.Up:
                case Key.Down:
                    e.Handled = true;
                    Navigate(e.Key == Key.Up ? FocusNavigationDirection.Up : FocusNavigationDirection.Down);
                    return;
            }
        }

        /// <summary>Keys and controllers hide the pointer (and hovering stops moving the highlight) until the mouse moves.</summary>
        void KeysMode(bool on)
        {
            if (Clickable.KeysMode == on) return;
            Clickable.KeysMode = on;
            Mouse.OverrideCursor = on ? Cursors.None : null;
            if (on) lastMouse = Mouse.GetPosition(this);
        }

        /// <summary>
        /// An arrow key or controller direction. A slider or choice you're changing uses left and right itself;
        /// otherwise the highlight moves to the nearest thing that way. It never wraps round to the other end,
        /// it looks inside the same scrolling area first, and going back the way you came returns you to where you were.
        /// </summary>
        public void Navigate(FocusNavigationDirection dir)
        {
            var focused = Keyboard.FocusedElement as UIElement;
            DependencyObject scope = OverlayOpen ? (DependencyObject)overlay : stage;
            if (focused == null || !IsInside(focused, scope))
            {
                if (OverlayOpen) Descendants(overlay).OfType<Clickable>().FirstOrDefault()?.Focus();
                else FocusFirst();
                return;
            }
            bool sideways = dir == FocusNavigationDirection.Left || dir == FocusNavigationDirection.Right;
            if (focused is Clickable cl)
            {
                bool live = !cl.NeedsEngage || cl.Engaged;
                if (live && cl.Steer != null && cl.Steer(dir)) return;
                if (live && sideways && cl.Adjust != null && cl.Adjust(dir == FocusNavigationDirection.Left ? -1 : 1)) return;
                if (cl.Engaged)
                {
                    if (sideways) return;          // changing it: left and right stay here
                    cl.SetEngaged(false);          // up or down: done changing it, move on
                }
            }
            if (!(focused is FrameworkElement from)) return;

            // Back the way you came: return to where you were.
            if (navTo == from && navFrom != null && dir == Opposite(navDir) && navFrom.IsVisible && IsInside(navFrom, scope))
            {
                var back = navFrom;
                MoveTo(from, back, dir);
                return;
            }
            var root = (Visual)scope;
            var all = Descendants(scope).OfType<FrameworkElement>()
                .Where(f => f != from && (f is Clickable || f is TextBox) && f.Focusable && f.IsVisible && f.IsEnabled)
                .ToList();
            var fromRect = BoundsOf(from, root);
            // Inside the same scrolling area (innermost first), then the screen's own idea, then anywhere.
            foreach (var area in ScrollAreas(from))
            {
                var inside = Best(fromRect, all.Where(f => IsInside(f, area)), dir, root);
                if (inside != null)
                {
                    MoveTo(from, inside, dir);
                    return;
                }
            }
            if (!OverlayOpen && Current?.Escape(from, dir) is FrameworkElement escape && escape.IsVisible)
            {
                MoveTo(from, escape, dir);
                return;
            }
            var best = Best(fromRect, all, dir, root);
            if (best != null) MoveTo(from, best, dir);
        }

        void MoveTo(FrameworkElement from, FrameworkElement to, FocusNavigationDirection dir)
        {
            navFrom = from;
            navTo = to;
            navDir = dir;
            to.Focus();
            // Keep a little of what's above in view (like the section name), and back at the very top
            // everything returns to where it started.
            Dispatcher.BeginInvoke(new Action(() => KeepContextAbove(to)), DispatcherPriority.Loaded);
        }

        static void KeepContextAbove(FrameworkElement e)
        {
            foreach (var sv in ScrollAreas(e))
            {
                if (sv.VerticalScrollBarVisibility == ScrollBarVisibility.Disabled || !(sv.Content is UIElement content)) continue;
                double top;
                try
                {
                    top = e.TransformToAncestor(content).TransformBounds(new Rect(e.RenderSize)).Top;
                }
                catch
                {
                    continue;
                }
                double want = Math.Max(0, top - 70);
                if (want < 80) want = 0;   // near the top: all the way back to the start
                if (sv.VerticalOffset > want) sv.ScrollToVerticalOffset(want);
            }
        }

        /// <summary>
        /// How far two things may overlap and still count as one beside (or above) the other. Anything that overlaps
        /// more, like a swatch under the left end of a wide row, isn't to its left: it's below it.
        /// </summary>
        static double Beside(double a, double b) => Math.Min(a, b) * 0.3;

        static FocusNavigationDirection Opposite(FocusNavigationDirection d) =>
            d == FocusNavigationDirection.Up ? FocusNavigationDirection.Down
            : d == FocusNavigationDirection.Down ? FocusNavigationDirection.Up
            : d == FocusNavigationDirection.Left ? FocusNavigationDirection.Right : FocusNavigationDirection.Left;

        static IEnumerable<ScrollViewer> ScrollAreas(DependencyObject e)
        {
            for (var d = e; d != null; d = VisualTreeHelper.GetParent(d) ?? LogicalTreeHelper.GetParent(d))
            {
                if (d is ScrollViewer sv) yield return sv;
            }
        }

        /// <summary>Where an element is on screen (in the given root's coordinates), ignoring the lift on a highlighted tile.</summary>
        public static Rect BoundsOf(UIElement e, Visual root)
        {
            try
            {
                var r = e.TransformToAncestor(root).TransformBounds(new Rect(e.RenderSize));
                if (e is Clickable c && c.Lift && c.IsKeyboardFocused)
                {
                    // Undo the 1.07 lift and the 6px rise so it lines up with its neighbours.
                    double w = r.Width / 1.07, h = r.Height / 1.07;
                    r = new Rect(r.X + (r.Width - w) / 2, r.Y + (r.Height - h) / 2 + 6, w, h);
                }
                return r;
            }
            catch
            {
                return Rect.Empty;
            }
        }

        /// <summary>
        /// The nearest element that way: the gap in that direction counts most, then how far it's off to the side
        /// (anything lined up with you wins over something diagonal).
        /// </summary>
        static FrameworkElement Best(Rect from, IEnumerable<FrameworkElement> candidates, FocusNavigationDirection dir, Visual root)
        {
            FrameworkElement best = null;
            double bestScore = double.MaxValue;
            double fcx = from.X + from.Width / 2, fcy = from.Y + from.Height / 2;
            foreach (var c in candidates)
            {
                var r = BoundsOf(c, root);
                if (r.IsEmpty || r.Width < 1 || r.Height < 1) continue;
                double cx = r.X + r.Width / 2, cy = r.Y + r.Height / 2;
                double gap, side, overlap;
                switch (dir)
                {
                    case FocusNavigationDirection.Down:
                        if (cy <= fcy + 2 || r.Top < from.Bottom - Beside(from.Height, r.Height)) continue;
                        gap = Math.Max(0, r.Top - from.Bottom);
                        overlap = Math.Min(from.Right, r.Right) - Math.Max(from.Left, r.Left);
                        side = overlap > 0 ? 0 : -overlap;
                        break;
                    case FocusNavigationDirection.Up:
                        if (cy >= fcy - 2 || r.Bottom > from.Top + Beside(from.Height, r.Height)) continue;
                        gap = Math.Max(0, from.Top - r.Bottom);
                        overlap = Math.Min(from.Right, r.Right) - Math.Max(from.Left, r.Left);
                        side = overlap > 0 ? 0 : -overlap;
                        break;
                    case FocusNavigationDirection.Right:
                        if (cx <= fcx + 2 || r.Left < from.Right - Beside(from.Width, r.Width)) continue;
                        gap = Math.Max(0, r.Left - from.Right);
                        overlap = Math.Min(from.Bottom, r.Bottom) - Math.Max(from.Top, r.Top);
                        side = overlap > 0 ? 0 : -overlap;
                        break;
                    default:
                        if (cx >= fcx - 2 || r.Right > from.Left + Beside(from.Width, r.Width)) continue;
                        gap = Math.Max(0, from.Left - r.Right);
                        overlap = Math.Min(from.Bottom, r.Bottom) - Math.Max(from.Top, r.Top);
                        side = overlap > 0 ? 0 : -overlap;
                        break;
                }
                bool vertical = dir == FocusNavigationDirection.Up || dir == FocusNavigationDirection.Down;
                // Tie-break on how far the centres are apart sideways, so Down picks the one most nearly below.
                double drift = vertical ? Math.Abs(cx - fcx) : Math.Abs(cy - fcy);
                double score = gap + side * 4 + drift * 0.05;
                if (score < bestScore)
                {
                    bestScore = score;
                    best = c;
                }
            }
            return best;
        }

        static bool IsInside(DependencyObject child, DependencyObject parent)
        {
            for (var d = child; d != null; d = LogicalTreeHelper.GetParent(d) ?? VisualTreeHelper.GetParent(d))
            {
                if (d == parent) return true;
            }
            return false;
        }

        // ------------------------------------------------------------------ pop-ups

        /// <summary>A pop-up list of choices, like Android's options menu.</summary>
        public void ShowMenu(string title, string message, IList<(string label, Action act)> options)
        {
            var sp = new StackPanel();
            sp.Children.Add(Ui.T(title, 22, Colors.White, FontWeights.Medium));
            if (!string.IsNullOrEmpty(message))
            {
                var m = Ui.Wrap(message, 14, Ui.Dim);
                m.Margin = new Thickness(0, 8, 0, 0);
                sp.Children.Add(m);
            }
            var list = new StackPanel { Margin = new Thickness(0, 18, 0, 0) };
            foreach (var o in options)
            {
                var act = o.act;
                list.Children.Add(Ui.Row(o.label, null, null, () =>
                {
                    CloseOverlay();
                    act?.Invoke();
                }));
            }
            sp.Children.Add(options.Count > 7 ? (UIElement)new ScrollViewer
            {
                Content = list,
                MaxHeight = 430,
                VerticalScrollBarVisibility = ScrollBarVisibility.Hidden,
                Focusable = false
            } : list);
            ShowPanel(sp, 540);
        }

        public void Confirm(string title, string message, string yes, Action onYes)
        {
            ShowMenu(title, message, new List<(string, Action)> { (yes, onYes), ("Cancel", null) });
        }

        /// <summary>Shows any content in a pop-up. onClosed runs however it closes.</summary>
        public void ShowPanel(UIElement content, double width, Action onClosed = null)
        {
            CloseOverlay();
            overlay.Children.Clear();
            var panel = new Border
            {
                Width = width,
                Background = Ui.B(Ui.C(0x11141B)),
                BorderBrush = Ui.B(Ui.C(0x2A3040)),
                BorderThickness = new Thickness(1),
                CornerRadius = new CornerRadius(14),
                Padding = new Thickness(30, 26, 30, 24),
                HorizontalAlignment = HorizontalAlignment.Center,
                VerticalAlignment = VerticalAlignment.Center,
                Child = content,
                Effect = new DropShadowEffect { BlurRadius = 60, ShadowDepth = 0, Opacity = 0.6 }
            };
            overlay.Children.Add(panel);
            overlayClosed = onClosed;
            stage.IsEnabled = false;
            overlayHost.Visibility = Visibility.Visible;
            panel.Opacity = 0;
            panel.BeginAnimation(OpacityProperty, new DoubleAnimation(0, 1, TimeSpan.FromMilliseconds(160)));
            Dispatcher.BeginInvoke(new Action(() =>
                Descendants(overlay).OfType<Clickable>().FirstOrDefault()?.Focus()), DispatcherPriority.Loaded);
        }

        public void CloseOverlay()
        {
            if (!OverlayOpen) return;
            overlayHost.Visibility = Visibility.Collapsed;
            overlay.Children.Clear();
            stage.IsEnabled = true;
            var closed = overlayClosed;
            overlayClosed = null;
            closed?.Invoke();
            Dispatcher.BeginInvoke(new Action(() =>
            {
                if (!(Keyboard.FocusedElement is UIElement f) || !IsInside(f, stage)) FocusFirst();
            }), DispatcherPriority.Loaded);
        }

        public void Toast(string text)
        {
            toastText.Text = text;
            var a = new DoubleAnimationUsingKeyFrames();
            a.KeyFrames.Add(new LinearDoubleKeyFrame(1, KeyTime.FromTimeSpan(TimeSpan.FromMilliseconds(150))));
            a.KeyFrames.Add(new LinearDoubleKeyFrame(1, KeyTime.FromTimeSpan(TimeSpan.FromMilliseconds(2800))));
            a.KeyFrames.Add(new LinearDoubleKeyFrame(0, KeyTime.FromTimeSpan(TimeSpan.FromMilliseconds(3200))));
            toast.BeginAnimation(OpacityProperty, a);
        }

        // ------------------------------------------------------------------ apps, the desktop and coming back

        public void Launch(AppEntry a)
        {
            if (a != null && a.Id == Catalog.UpdaterId)
            {
                Go(new UpdateView(true));
                return;
            }
            if (a != null)
            {
                Settings.Current.Remember(a.Id);
                Settings.Save();
            }
            launchedAt = DateTime.Now;
            string name = Settings.Current.NameOf(a);
            if (Catalog.Launch(a)) Toast("Opening " + name + "…");
            else Toast("Couldn't open " + name);
        }

        /// <summary>The Desktop button: steps aside so you can use Windows.</summary>
        public void ShowDesktop()
        {
            desktopMode = true;
            if (!WindowsIntegration.DesktopRunning) WindowsIntegration.StartDesktop();
            WindowState = WindowState.Minimized;
        }

        /// <summary>The shortcut, the controller combo or opening SimpleLauncher again.</summary>
        public void BringBack(bool home)
        {
            desktopMode = false;
            if (!IsVisible) Show();
            if (WindowState == WindowState.Minimized) WindowState = Settings.Current.FullScreen ? WindowState.Maximized : WindowState.Normal;
            Activate();
            Topmost = true;
            Topmost = false;
            if (hwnd != IntPtr.Zero) Native.ForceForeground(hwnd);
            if (home) GoHome();
        }

        /// <summary>"Come back when an app closes": if Windows ends up showing the bare desktop, SimpleLauncher steps back in.</summary>
        void Watch()
        {
            var s = Settings.Current;
            if (!s.ComeBack || desktopMode || IsActive || !s.SetupDone) return;
            if ((DateTime.Now - launchedAt).TotalSeconds < 6) return;
            IntPtr fg = Native.GetForegroundWindow();
            string cls = fg == IntPtr.Zero ? "" : Native.ClassOf(fg);
            if (fg == IntPtr.Zero || cls == "Progman" || cls == "WorkerW") BringBack(false);
        }
    }
}
