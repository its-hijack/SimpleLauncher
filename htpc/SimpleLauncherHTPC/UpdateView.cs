using System;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Media;

namespace SimpleLauncherHTPC
{
    /// <summary>
    /// Software update, the same design as on TV: the version on this PC and the newest on GitHub side by side,
    /// that build's notes, and the switch for checking automatically (and the green dots).
    /// </summary>
    public class UpdateView : View
    {
        enum State { Checking, UpToDate, Available, Failed }

        readonly bool fromHome;
        State state = State.Checking;
        bool started;

        /// <param name="fromHome">Opened from the Launcher Updater tile: Back goes straight home.</param>
        public UpdateView(bool fromHome)
        {
            this.fromHome = fromHome;
        }

        public override void Build()
        {
            if (!started)
            {
                started = true;
                Check();
            }
            var s = Settings.Current;
            var latest = Updater.LastLatest;
            var page = new Grid { Margin = new Thickness(56, 40, 56, 34) };
            page.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
            page.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(36) });
            page.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(340) });
            Children.Add(page);

            // ---- left: hero, versions, notes
            var left = new DockPanel();
            var hero = new StackPanel { Orientation = Orientation.Horizontal };
            var mark = new Grid { Width = 74, Height = 74 };
            mark.Children.Add(new Border { CornerRadius = new CornerRadius(18), Background = new LinearGradientBrush(Ui.Darken(Ui.Accent, 0.6), Ui.C(0x10131A), 45) });
            var arrows = Ui.Icon(Ui.UpdateIcon, 38, Colors.White, 3);
            arrows.HorizontalAlignment = HorizontalAlignment.Center;
            arrows.VerticalAlignment = VerticalAlignment.Center;
            mark.Children.Add(arrows);
            if (state == State.Available)
            {
                var dot = Ui.Dot(16);
                dot.HorizontalAlignment = HorizontalAlignment.Right;
                dot.VerticalAlignment = VerticalAlignment.Top;
                dot.Margin = new Thickness(0, -3, -3, 0);
                mark.Children.Add(dot);
            }
            hero.Children.Add(mark);
            var titles = new StackPanel { Margin = new Thickness(20, 0, 0, 0), VerticalAlignment = VerticalAlignment.Center };
            titles.Children.Add(Ui.T("Software update", 32, Colors.White, FontWeights.Medium));
            string status = state == State.Checking ? "Checking GitHub for the newest SimpleLauncher for Windows…"
                : state == State.Failed ? "Couldn't reach GitHub. Check the PC's internet connection."
                : state == State.Available ? "Build " + latest.Build + " is ready to install."
                : "You're up to date.";
            titles.Children.Add(Ui.T(status, 16, state == State.Available ? Ui.Green : Ui.Dim));
            hero.Children.Add(titles);
            DockPanel.SetDock(hero, Dock.Top);
            left.Children.Add(hero);

            var versions = new Grid { Margin = new Thickness(0, 26, 0, 18) };
            versions.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
            versions.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(16) });
            versions.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
            versions.Children.Add(VersionCard("ON THIS PC", BuildInfo.Release, "Build " + BuildInfo.BuildTag, false));
            string gh = state == State.Checking ? "Checking…" : latest == null ? "Not found" : "Build " + latest.Build;
            string ghSub = latest?.Date != null ? "Released " + latest.Date : state == State.Failed ? "Couldn't check" : "";
            var right = VersionCard("ON GITHUB", gh, ghSub, state == State.Available);
            Grid.SetColumn(right, 2);
            versions.Children.Add(right);
            DockPanel.SetDock(versions, Dock.Top);
            left.Children.Add(versions);

            var notesRelease = state == State.Available ? latest : Updater.LastCurrent;
            string notes = Updater.TidyNotes(notesRelease?.Notes);
            var notesBox = new StackPanel();
            notesBox.Children.Add(Ui.Section(state == State.Available ? "What's in build " + latest.Build : "What's in your version", 0));
            var text = Ui.Wrap(notes ?? (state == State.Checking ? "Loading the notes…" : "No notes for this build."), 14, Ui.C(0xC9CFDA));
            notesBox.Children.Add(text);
            left.Children.Add(new Border
            {
                Background = Ui.B(Ui.Panel), CornerRadius = new CornerRadius(14), Padding = new Thickness(22, 18, 22, 18),
                Child = Ui.Scroll(notesBox, false, false)
            });
            page.Children.Add(left);

            // ---- right: buttons and the automatic check
            var side = new StackPanel { VerticalAlignment = VerticalAlignment.Bottom };
            if (state == State.Available)
            {
                var install = Ui.Pill("Download and install", () => Updater.Install(Host, latest), true);
                install.Tag = "install";
                side.Children.Add(install);
                var note = Ui.Wrap("SimpleLauncher closes while it installs, then opens again.", 12, Ui.Label);
                note.Margin = new Thickness(4, 8, 0, 14);
                side.Children.Add(note);
            }
            else
            {
                var again = Ui.Pill(state == State.Checking ? "Checking…" : "Check again", () =>
                {
                    if (state == State.Checking) return;
                    state = State.Checking;
                    Host.Refresh("again");
                    Check();
                }, true);
                again.Tag = "again";
                again.Margin = new Thickness(0, 0, 0, 14);
                side.Children.Add(again);
            }
            var back = Ui.Pill(fromHome ? "Back to home" : "Back", Leave);
            back.Tag = "back";
            back.Margin = new Thickness(0, 0, 0, 26);
            side.Children.Add(back);
            side.Children.Add(Ui.Section("Automatic updates", 0));
            side.Children.Add(Tagged(Ui.Toggle("Check for updates automatically",
                "Every few hours. A small green dot on Settings and Launcher Updater says when one's out.", s.AutoUpdate, v =>
                {
                    s.AutoUpdate = v;
                    Settings.Save();
                }), "auto"));
            var releases = Ui.Row("All releases", "On GitHub", "Open ›", () => WindowsIntegration.OpenUrl("https://github.com/" + BuildInfo.Repo + "/releases"));
            releases.Tag = "releases";
            side.Children.Add(releases);
            Grid.SetColumn(side, 2);
            page.Children.Add(side);
        }

        static T Tagged<T>(T e, string tag) where T : FrameworkElement
        {
            e.Tag = tag;
            return e;
        }

        FrameworkElement VersionCard(string label, string big, string small, bool fresh)
        {
            var sp = new StackPanel();
            var head = new StackPanel { Orientation = Orientation.Horizontal };
            head.Children.Add(Ui.T(label, 12, Ui.Label, FontWeights.SemiBold));
            if (fresh)
            {
                var dot = Ui.Dot(10);
                dot.Margin = new Thickness(8, 0, 0, 0);
                dot.BorderThickness = new Thickness(0);
                head.Children.Add(dot);
            }
            sp.Children.Add(head);
            var b = Ui.T(big, 26, Colors.White, FontWeights.Medium);
            b.Margin = new Thickness(0, 8, 0, 2);
            sp.Children.Add(b);
            sp.Children.Add(Ui.T(small, 14, Ui.Dim));
            return new Border
            {
                Background = Ui.B(fresh ? Ui.Selected : Ui.Panel), CornerRadius = new CornerRadius(14), Padding = new Thickness(22, 16, 22, 18),
                BorderBrush = Ui.B(fresh ? Ui.Green : Ui.Line), BorderThickness = new Thickness(fresh ? 2 : 1), Child = sp
            };
        }

        async void Check()
        {
            try
            {
                var r = await Updater.Latest();
                state = r != null && Updater.Compare(r.Build, BuildInfo.BuildTag) > 0 ? State.Available : State.UpToDate;
            }
            catch
            {
                state = State.Failed;
            }
            if (Host != null && Host.Current == this && !Host.OverlayOpen) Host.Refresh(state == State.Available ? "install" : null);
        }

        void Leave()
        {
            if (fromHome) Host.GoHome();
            else Host.GoBack();
        }

        public override bool Back()
        {
            if (!fromHome) return false;
            Host.GoHome();
            return true;
        }

        public override IInputElement FirstFocus => MainWindow.FindTag(this, state == State.Available ? "install" : "again");
    }
}
