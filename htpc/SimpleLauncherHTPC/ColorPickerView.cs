using System;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using System.Windows.Media;
using System.Windows.Media.Effects;

namespace SimpleLauncherHTPC
{
    /// <summary>
    /// Your own colour, for the accent or the background: a colour square (how strong and how bright) and a
    /// rainbow (which colour), with a preview. Mouse: click or drag. Keyboard, remote or controller: arrows change it,
    /// Enter moves on (square, then rainbow, then the button), and at the edges the arrows move away as usual.
    /// </summary>
    public class ColorPickerView : View
    {
        const double SqW = 640, SqH = 250, HueH = 38;

        readonly bool background;
        double hue, sat, val;

        Border hueFill, sample, previewBox;
        Canvas squareKnobs, hueKnobs;
        Border squareKnob, hueKnob;
        TextBlock hex, readable;
        Clickable square, hueBar, use;
        bool mouseDown;

        /// <param name="background">True: your own background colour. False: your own accent colour.</param>
        public ColorPickerView(bool background)
        {
            this.background = background;
            var s = Settings.Current;
            Color start = background
                ? (s.BgOwn >= 0 ? Ui.C((uint)s.BgOwn) : Ui.C(0x2A1420))
                : (s.AccentOwn >= 0 ? Ui.C((uint)s.AccentOwn) : Ui.Accent);
            ToHsv(start, out hue, out sat, out val);
            if (sat < 0.15) sat = 0.8;   // starting from white or grey: give the square somewhere to be
        }

        public override void Build()
        {
            var page = new DockPanel { Margin = new Thickness(56, 40, 56, 34) };
            Children.Add(page);

            var head = new StackPanel { Orientation = Orientation.Horizontal };
            head.Children.Add(Ui.Logo(36));
            var title = Ui.T(background ? "Your own background colour" : "Your own accent colour", 28, Colors.White, FontWeights.Medium);
            title.Margin = new Thickness(14, 0, 0, 0);
            title.VerticalAlignment = VerticalAlignment.Center;
            head.Children.Add(title);
            DockPanel.SetDock(head, Dock.Top);
            page.Children.Add(head);

            var cols = new Grid { Margin = new Thickness(0, 26, 0, 0) };
            cols.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(390) });
            cols.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(36) });
            cols.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
            page.Children.Add(cols);

            // ---- left: how it looks
            var left = new StackPanel();
            left.Children.Add(Ui.Section("How it looks", 0));
            previewBox = new Border { CornerRadius = new CornerRadius(14), BorderBrush = Ui.B(Ui.A(0xFFFFFF, 0.12)), BorderThickness = new Thickness(1), Height = 220, ClipToBounds = true };
            previewBox.Child = background ? Ui.MiniHome(388) : AccentSample();
            left.Children.Add(previewBox);
            readable = Ui.Wrap("", 14, Ui.Dim);
            readable.Margin = new Thickness(2, 12, 0, 0);
            left.Children.Add(readable);
            var keep = Ui.Wrap("Your colour is kept as a swatch next to the others, so you can switch back to it any time.", 13, Ui.Label);
            keep.Margin = new Thickness(2, 10, 0, 0);
            left.Children.Add(keep);
            cols.Children.Add(left);

            // ---- right: the square, the rainbow and the buttons
            // No fixed width: the square and rainbow (with their highlight ring and knobs) always fit whole.
            var right = new StackPanel { HorizontalAlignment = HorizontalAlignment.Left, Margin = new Thickness(14, 0, 0, 0) };
            var top = new Grid { Margin = new Thickness(0, 0, 0, 12) };
            top.Children.Add(Ui.T("Pick a colour", 18, Colors.White, FontWeights.Medium));
            var hexRow = new StackPanel { Orientation = Orientation.Horizontal, HorizontalAlignment = HorizontalAlignment.Right };
            sample = new Border { Width = 28, Height = 28, CornerRadius = new CornerRadius(7), BorderBrush = Ui.B(Ui.A(0xFFFFFF, 0.2)), BorderThickness = new Thickness(1) };
            hexRow.Children.Add(sample);
            hex = Ui.T("", 16, Colors.White, FontWeights.SemiBold);
            hex.Margin = new Thickness(10, 0, 0, 0);
            hex.VerticalAlignment = VerticalAlignment.Center;
            hexRow.Children.Add(hex);
            top.Children.Add(hexRow);
            right.Children.Add(top);

            // First the rainbow (which colour), then the square (how strong and how bright): pick a colour, then its shade.
            var hb = new Grid { Width = SqW, Height = HueH };
            var rainbow = new GradientStopCollection();
            for (int i = 0; i <= 6; i++) rainbow.Add(new GradientStop(FromHsv(i * 60, 1, 1), i / 6.0));
            hb.Children.Add(new Border { CornerRadius = new CornerRadius(HueH / 2), Background = new LinearGradientBrush(rainbow, 0) });
            hueKnobs = new Canvas();
            hueKnob = Knob(30);
            hueKnobs.Children.Add(hueKnob);
            hb.Children.Add(hueKnobs);
            hueBar = new Clickable
            {
                Child = hb, CornerRadius = new CornerRadius(HueH / 2 + 3), BorderThickness = new Thickness(3), FocusBorder = Ui.B(Colors.White),
                Tag = "hue", Margin = new Thickness(0, 0, 0, 16), Cursor = Cursors.Cross, NeedsEngage = true, HorizontalAlignment = HorizontalAlignment.Left
            };
            // Selected: left and right change the colour. Up or down: done, move on.
            hueBar.Steer = d =>
            {
                if (d == FocusNavigationDirection.Left || d == FocusNavigationDirection.Right)
                {
                    hue = (hue + (d == FocusNavigationDirection.Left ? -6 : 6) + 360) % 360;
                    Update();
                    return true;
                }
                return false;
            };
            hueBar.Clicked += () =>
            {
                if (mouseDown) { mouseDown = false; return; }
                hueBar.SetEngaged(!hueBar.Engaged);
            };
            hueBar.EngagedChanged = _ => UpdateHint();
            Drag(hueBar, p =>
            {
                hue = Clamp01(p.X / SqW) * 359.9;
                Update();
            });
            right.Children.Add(hueBar);

            // The square: white to the colour across, and darker going down.
            var sq = new Grid { Width = SqW, Height = SqH };
            hueFill = new Border { CornerRadius = new CornerRadius(12) };
            sq.Children.Add(hueFill);
            sq.Children.Add(new Border { CornerRadius = new CornerRadius(12), Background = new LinearGradientBrush(Ui.A(0x000000, 0), Ui.A(0x000000, 1), 90) });
            squareKnobs = new Canvas();
            squareKnob = Knob(26);
            squareKnobs.Children.Add(squareKnob);
            sq.Children.Add(squareKnobs);
            square = new Clickable
            {
                Child = sq, CornerRadius = new CornerRadius(14), BorderThickness = new Thickness(3), FocusBorder = Ui.B(Colors.White), Tag = "square",
                Cursor = Cursors.Cross, NeedsEngage = true, HorizontalAlignment = HorizontalAlignment.Left
            };
            // Selected: all four arrows change the shade (stopping at the edges). Select again when done.
            square.Steer = d =>
            {
                if (d == FocusNavigationDirection.Left) sat -= 0.05;
                else if (d == FocusNavigationDirection.Right) sat += 0.05;
                else if (d == FocusNavigationDirection.Up) val += 0.05;
                else val -= 0.05;
                sat = Clamp01(sat);
                val = Clamp01(val);
                Update();
                return true;
            };
            square.Clicked += () =>
            {
                if (mouseDown) { mouseDown = false; return; }
                square.SetEngaged(!square.Engaged);
            };
            square.EngagedChanged = _ => UpdateHint();
            Drag(square, p =>
            {
                sat = Clamp01(p.X / SqW);
                val = Clamp01(1 - p.Y / SqH);
                Update();
            });
            right.Children.Add(square);

            var foot = new Grid { Margin = new Thickness(0, 20, 0, 0) };
            foot.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
            foot.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
            hint = Ui.Wrap("", 13, Ui.Label);
            hint.VerticalAlignment = VerticalAlignment.Center;
            hint.Margin = new Thickness(0, 0, 16, 0);
            UpdateHint();
            foot.Children.Add(hint);
            var buttons = new StackPanel { Orientation = Orientation.Horizontal };
            var cancel = Ui.Pill("Cancel", () => Host.GoBack());
            cancel.Tag = "cancel";
            buttons.Children.Add(cancel);
            use = Ui.Pill(background ? "Use as background" : "Use this colour", Save, true);
            use.Tag = "use";
            use.Margin = new Thickness(10, 0, 0, 0);
            buttons.Children.Add(use);
            Grid.SetColumn(buttons, 1);
            foot.Children.Add(buttons);
            right.Children.Add(foot);
            Grid.SetColumn(right, 2);
            cols.Children.Add(right);

            Update();
        }

        public override IInputElement FirstFocus => hueBar;

        TextBlock hint;

        void UpdateHint()
        {
            if (hint == null) return;
            hint.Text = hueBar.Engaged ? "Left and right change the colour. Select when done."
                : square.Engaged ? "The arrows change the shade. Select when done."
                : "Select the rainbow or the square to change it. Mouse: click or drag.";
            hint.Foreground = Ui.B(hueBar.Engaged || square.Engaged ? Ui.Accent : Ui.Label);
        }

        static Border Knob(double size) => new Border
        {
            Width = size, Height = size, CornerRadius = new CornerRadius(size / 2), BorderBrush = Brushes.White, BorderThickness = new Thickness(3),
            Effect = new DropShadowEffect { BlurRadius = 6, ShadowDepth = 0, Opacity = 0.7 }, IsHitTestVisible = false
        };

        /// <summary>Click or drag on the square or the rainbow.</summary>
        void Drag(Clickable c, Action<Point> set)
        {
            var target = (FrameworkElement)c.Child;
            c.PreviewMouseLeftButtonDown += (s, e) =>
            {
                mouseDown = true;
                c.Focus();
                target.CaptureMouse();
                set(e.GetPosition(target));
            };
            target.MouseMove += (s, e) =>
            {
                if (target.IsMouseCaptured) set(e.GetPosition(target));
            };
            target.MouseLeftButtonUp += (s, e) => target.ReleaseMouseCapture();
        }

        /// <summary>A little home screen piece in the accent colour: a highlighted tile, a switch and the size dots.</summary>
        FrameworkElement AccentSample()
        {
            var g = new Grid { Background = Ui.B(Ui.BgColour) };
            // Room round the glow, so the box doesn't cut it off.
            var sp = new StackPanel { Margin = new Thickness(36, 36, 20, 0) };
            var tiles = new StackPanel { Orientation = Orientation.Horizontal };
            for (int i = 0; i < 3; i++)
            {
                tiles.Children.Add(new Border
                {
                    Width = 84, Height = 47, CornerRadius = new CornerRadius(8), Margin = new Thickness(0, 0, 16, 0),
                    Background = new LinearGradientBrush(Ui.C(0x2B3550), Ui.C(0x151A26), 45),
                    BorderBrush = i == 0 ? Brushes.White : null, BorderThickness = new Thickness(i == 0 ? 3 : 0), Tag = i == 0 ? "glow" : null
                });
            }
            sp.Children.Add(tiles);
            var row = new StackPanel { Orientation = Orientation.Horizontal, Margin = new Thickness(0, 34, 0, 0) };
            row.Children.Add(new Border { Width = 44, Height = 24, CornerRadius = new CornerRadius(12), Tag = "track", Child = new Border { Width = 20, Height = 20, CornerRadius = new CornerRadius(10), Background = Brushes.White, HorizontalAlignment = HorizontalAlignment.Right, Margin = new Thickness(0, 0, 2, 0) } });
            var dots = new StackPanel { Orientation = Orientation.Horizontal, Margin = new Thickness(24, 0, 0, 0), VerticalAlignment = VerticalAlignment.Center };
            for (int i = 0; i < 5; i++) dots.Children.Add(new Border { Width = 22, Height = 8, CornerRadius = new CornerRadius(4), Margin = new Thickness(0, 0, 5, 0), Tag = i < 3 ? "dot" : null, Background = Ui.B(Ui.Track) });
            row.Children.Add(dots);
            sp.Children.Add(row);
            g.Children.Add(sp);
            return g;
        }

        void Update()
        {
            var c = FromHsv(hue, sat, val);
            hueFill.Background = new LinearGradientBrush(Colors.White, FromHsv(hue, 1, 1), 0);
            Canvas.SetLeft(squareKnob, sat * SqW - squareKnob.Width / 2);
            Canvas.SetTop(squareKnob, (1 - val) * SqH - squareKnob.Height / 2);
            squareKnob.Background = Ui.B(c);
            Canvas.SetLeft(hueKnob, hue / 360.0 * SqW - hueKnob.Width / 2);
            Canvas.SetTop(hueKnob, (HueH - hueKnob.Height) / 2);
            hueKnob.Background = Ui.B(FromHsv(hue, 1, 1));
            sample.Background = Ui.B(c);
            hex.Text = "#" + Ui.Rgb(c).ToString("X6");

            if (background)
            {
                previewBox.Background = Ui.B(c);
                bool bright = Luminance(c) > 0.18;
                readable.Text = bright
                    ? "Quite bright: white text may be hard to read. Darker shades work best."
                    : "Easy to read: white text stands out well on this.";
                readable.Foreground = Ui.B(bright ? Ui.C(0xE5A00D) : Ui.C(0x86EFAC));
            }
            else
            {
                readable.Text = "The glow around the highlighted app, the switches and the size dots.";
                foreach (var d in MainWindow.Descendants(previewBox))
                {
                    if (!(d is Border b)) continue;
                    if ("glow".Equals(b.Tag)) b.Effect = new DropShadowEffect { Color = c, BlurRadius = 30, ShadowDepth = 0, Opacity = 0.9 };
                    else if ("track".Equals(b.Tag) || "dot".Equals(b.Tag)) b.Background = Ui.B(c);
                }
            }
        }

        void Save()
        {
            var s = Settings.Current;
            int rgb = (int)Ui.Rgb(FromHsv(hue, sat, val));
            if (background)
            {
                s.BgOwn = rgb;
                s.BgColour = Ui.BgColors.Length;
                s.BgMode = "colour";
                Settings.Save();
                Host.ApplyBackground();
            }
            else
            {
                s.AccentOwn = rgb;
                s.Accent = Ui.AccentColors.Length;
                Settings.Save();
            }
            Host.GoBack();
        }

        // ------------------------------------------------------------------ colour maths

        static double Clamp01(double v) => Math.Max(0, Math.Min(1, v));

        static double Luminance(Color c) => (0.2126 * c.R + 0.7152 * c.G + 0.0722 * c.B) / 255.0;

        public static Color FromHsv(double h, double s, double v)
        {
            h = ((h % 360) + 360) % 360;
            double c = v * s, x = c * (1 - Math.Abs(h / 60 % 2 - 1)), m = v - c;
            double r, g, b;
            if (h < 60) { r = c; g = x; b = 0; }
            else if (h < 120) { r = x; g = c; b = 0; }
            else if (h < 180) { r = 0; g = c; b = x; }
            else if (h < 240) { r = 0; g = x; b = c; }
            else if (h < 300) { r = x; g = 0; b = c; }
            else { r = c; g = 0; b = x; }
            return Color.FromRgb((byte)Math.Round((r + m) * 255), (byte)Math.Round((g + m) * 255), (byte)Math.Round((b + m) * 255));
        }

        public static void ToHsv(Color col, out double h, out double s, out double v)
        {
            double r = col.R / 255.0, g = col.G / 255.0, b = col.B / 255.0;
            double max = Math.Max(r, Math.Max(g, b)), min = Math.Min(r, Math.Min(g, b)), d = max - min;
            h = 0;
            if (d > 0)
            {
                if (max == r) h = 60 * (((g - b) / d) % 6);
                else if (max == g) h = 60 * ((b - r) / d + 2);
                else h = 60 * ((r - g) / d + 4);
            }
            if (h < 0) h += 360;
            s = max == 0 ? 0 : d / max;
            v = max;
        }
    }
}
