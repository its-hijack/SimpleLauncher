using System;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Controls.Primitives;
using System.Windows.Media;
using System.Windows.Media.Animation;

namespace SimpleLauncherHTPC
{
    /// <summary>
    /// "What's new in SimpleLauncher V1.2 (2.0)": shown once after SimpleLauncher updates to a new build
    /// (never on a first install), and any time from Settings › Danger Zone.
    /// </summary>
    public class WhatsNewView : View
    {
        /// <summary>Rewrite these for every build: title, then what changed.</summary>
        static readonly (string title, string text)[] Items =
        {
            ("Easier to get around", "The arrows go to what's really next to you, never jump back round to the top, and take you back where you came from. Up from your first apps goes to the buttons above them."),
            ("Change it when you mean to", "Select a slider or choice to change it, and select again when you're done. The colour picker now starts with the rainbow."),
            ("Your app names, your call", "Hide the names under your apps in Settings › Customisation, and put Continue Watching above or below your apps."),
            ("Nothing cut off", "Tiles, previews and colour swatches no longer get clipped at the edges, at every app size. The pointer hides while you use keys or a controller."),
            ("Make it yours", "A Customisation page with colour swatches, any accent or background colour you like, 15 app sizes and an optional Recently used row."),
            ("Updates that look after themselves", "A Software update screen and a Launcher Updater tile. A small green dot on Settings says when a new build is out.")
        };

        /// <summary>"V1.2 (2.0)": the release, then the build part of the tag 201226-2.0.</summary>
        public static string VersionLabel
        {
            get
            {
                string tag = BuildInfo.BuildTag;
                int dash = tag.IndexOf('-');
                return BuildInfo.Release + " (" + (dash >= 0 ? tag.Substring(dash + 1) : tag) + ")";
            }
        }

        /// <summary>True straight after an update to a build whose What's new hasn't been shown yet.</summary>
        public static bool Due => Settings.Current.SetupDone && Settings.Current.SeenBuild != BuildInfo.BuildTag;

        public static void MarkSeen()
        {
            Settings.Current.SeenBuild = BuildInfo.BuildTag;
            Settings.Save();
        }

        public override void Build()
        {
            MarkSeen();
            Children.Add(Drift());
            var page = new DockPanel { Margin = new Thickness(80, 50, 80, 44) };
            Children.Add(page);

            var head = new StackPanel { HorizontalAlignment = HorizontalAlignment.Center };
            var logo = Ui.Logo(84);
            logo.HorizontalAlignment = HorizontalAlignment.Center;
            head.Children.Add(logo);
            var title = Ui.T("What's new in SimpleLauncher " + VersionLabel, 34, Colors.White, FontWeights.Medium);
            title.HorizontalAlignment = HorizontalAlignment.Center;
            title.Margin = new Thickness(0, 18, 0, 0);
            head.Children.Add(title);
            var sub = Ui.T("SimpleLauncher for Windows has just been updated. Here's what changed.", 15, Ui.C(0xC9CFDA));
            sub.HorizontalAlignment = HorizontalAlignment.Center;
            sub.Margin = new Thickness(0, 8, 0, 0);
            head.Children.Add(sub);
            DockPanel.SetDock(head, Dock.Top);
            page.Children.Add(head);

            var bottom = new StackPanel { HorizontalAlignment = HorizontalAlignment.Center, Margin = new Thickness(0, 22, 0, 0) };
            var ok = Ui.Pill("Got it", Close, true, 16);
            ok.Tag = "ok";
            ok.Padding = new Thickness(46, 12, 46, 13);
            bottom.Children.Add(ok);
            DockPanel.SetDock(bottom, Dock.Bottom);
            page.Children.Add(bottom);

            var cards = new UniformGrid { Columns = 3, Margin = new Thickness(0, 30, 0, 0) };
            foreach (var (t, text) in Items)
            {
                var sp = new StackPanel();
                var dot = new Border { Width = 10, Height = 10, CornerRadius = new CornerRadius(5), Background = Ui.B(Ui.Accent), HorizontalAlignment = HorizontalAlignment.Left };
                sp.Children.Add(dot);
                var tt = Ui.T(t, 18, Colors.White, FontWeights.SemiBold);
                tt.Margin = new Thickness(0, 10, 0, 6);
                sp.Children.Add(tt);
                sp.Children.Add(Ui.Wrap(text, 14, Ui.C(0xC9CFDA)));
                cards.Children.Add(new Border
                {
                    Background = Ui.B(Ui.A(0x000000, 0.28)), BorderBrush = Ui.B(Ui.A(0xFFFFFF, 0.10)), BorderThickness = new Thickness(1),
                    CornerRadius = new CornerRadius(14), Padding = new Thickness(20, 18, 20, 18), Margin = new Thickness(0, 0, 16, 16), Child = sp
                });
            }
            page.Children.Add(cards);
        }

        /// <summary>A background that drifts slowly through the background colours, with a soft glow (as on the welcome screen).</summary>
        public static FrameworkElement Drift()
        {
            var g = new Grid { IsHitTestVisible = false };
            var brush = new SolidColorBrush(Ui.C(0x0B1426));
            g.Children.Add(new Border { Background = brush });
            uint[] colours = { 0x0B1426, 0x160F24, 0x0D1A14, 0x1B2230, 0x2A1420, 0x0B1426 };
            var anim = new ColorAnimationUsingKeyFrames { RepeatBehavior = RepeatBehavior.Forever };
            for (int i = 0; i < colours.Length; i++)
            {
                anim.KeyFrames.Add(new EasingColorKeyFrame(Ui.C(colours[i]), KeyTime.FromTimeSpan(TimeSpan.FromSeconds(i * 4.5)),
                    new SineEase { EasingMode = EasingMode.EaseInOut }));
            }
            brush.BeginAnimation(SolidColorBrush.ColorProperty, anim);
            g.Children.Add(new Border
            {
                Background = new RadialGradientBrush(Ui.A(Ui.Rgb(Ui.Accent), 0.20), Ui.A(0x000000, 0))
                {
                    RadiusX = 0.6, RadiusY = 0.55, Center = new Point(0.5, 0.42), GradientOrigin = new Point(0.5, 0.42)
                }
            });
            return g;
        }

        void Close()
        {
            if (Settings.Current.SetupDone) Host.GoBack();
            else Host.Replace(new SetupView());
        }

        public override IInputElement FirstFocus => MainWindow.FindTag(this, "ok");
    }
}
