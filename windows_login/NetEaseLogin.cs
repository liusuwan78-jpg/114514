using System;
using System.Collections.Generic;
using System.Drawing;
using System.IO;
using System.Text;
using System.Text.Json;
using System.Windows.Forms;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;

namespace NetEaseLogin
{
    internal sealed class LoginResult
    {
        public string cookie { get; set; }
    }

    internal static class Program
    {
        [STAThread]
        private static int Main(string[] args)
        {
            if (args.Length == 1 && args[0] == "--check-runtime")
                return CheckRuntime();

            Application.EnableVisualStyles();
            Application.SetCompatibleTextRenderingDefault(false);
            try
            {
                using (LoginForm form = new LoginForm())
                {
                    Application.Run(form);
                    if (form.LoginCookie != null)
                    {
                        string json = JsonSerializer.Serialize(
                            new LoginResult { cookie = form.LoginCookie });
                        Console.Out.Write(json);
                        Console.Out.Flush();
                        return 0;
                    }
                    if (form.ErrorCode != 2)
                        Console.Error.WriteLine(form.ErrorMessage ?? "Login helper failed.");
                    return form.ErrorCode;
                }
            }
            catch (Exception ex)
            {
                Console.Error.WriteLine(ex.Message);
                return 1;
            }
        }

        private static int CheckRuntime()
        {
            try
            {
                Console.WriteLine(CoreWebView2Environment.GetAvailableBrowserVersionString());
                return 0;
            }
            catch (WebView2RuntimeNotFoundException)
            {
                Console.Error.WriteLine("Microsoft Edge WebView2 Runtime is not installed.");
                return 3;
            }
            catch (Exception ex)
            {
                Console.Error.WriteLine(ex.Message);
                return 1;
            }
        }
    }

    internal sealed class LoginForm : Form
    {
        private readonly WebView2 browser;
        private readonly Label status;
        private readonly Timer loginTimer;
        private bool checking;
        private bool cancelled;

        internal string LoginCookie { get; private set; }
        internal string ErrorMessage { get; private set; }
        internal int ErrorCode { get; private set; }

        internal LoginForm()
        {
            ErrorCode = 2;
            Text = "网易云音乐账号登录";
            StartPosition = FormStartPosition.CenterScreen;
            ClientSize = new Size(500, 720);
            MinimumSize = new Size(420, 560);

            status = new Label
            {
                Dock = DockStyle.Fill,
                TextAlign = ContentAlignment.MiddleLeft,
                Padding = new Padding(12, 0, 12, 0),
                Text = "请在网易云官方页面完成登录，成功后此窗口会自动关闭。"
            };
            browser = new WebView2 { Dock = DockStyle.Fill };
            Button cancel = new Button
            {
                Dock = DockStyle.Fill,
                Margin = new Padding(120, 5, 120, 7),
                Text = "取消登录"
            };
            cancel.Click += delegate { Close(); };

            TableLayoutPanel layout = new TableLayoutPanel
            {
                Dock = DockStyle.Fill,
                ColumnCount = 1,
                RowCount = 3
            };
            layout.RowStyles.Add(new RowStyle(SizeType.Absolute, 48F));
            layout.RowStyles.Add(new RowStyle(SizeType.Percent, 100F));
            layout.RowStyles.Add(new RowStyle(SizeType.Absolute, 46F));
            layout.Controls.Add(status, 0, 0);
            layout.Controls.Add(browser, 0, 1);
            layout.Controls.Add(cancel, 0, 2);
            Controls.Add(layout);

            loginTimer = new Timer { Interval = 1500 };
            loginTimer.Tick += LoginTimer_Tick;
            Shown += LoginForm_Shown;
        }

        private async void LoginForm_Shown(object sender, EventArgs e)
        {
            try
            {
                string dataFolder = Path.Combine(
                    Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
                    "NetEaseDownloader", "WebView2");
                Directory.CreateDirectory(dataFolder);
                CoreWebView2Environment environment =
                    await CoreWebView2Environment.CreateAsync(null, dataFolder);
                if (cancelled || IsDisposed)
                    return;
                await browser.EnsureCoreWebView2Async(environment);
                if (cancelled || IsDisposed)
                    return;
                browser.CoreWebView2.Navigate("https://music.163.com/login");
                loginTimer.Start();
            }
            catch (WebView2RuntimeNotFoundException)
            {
                if (!cancelled)
                    Fail("Microsoft Edge WebView2 Runtime is not installed.", 3);
            }
            catch (Exception ex)
            {
                if (!cancelled && !IsDisposed)
                    Fail("登录组件初始化失败：" + ex.Message, 1);
            }
        }

        private async void LoginTimer_Tick(object sender, EventArgs e)
        {
            await CheckLogin();
        }

        private async System.Threading.Tasks.Task CheckLogin()
        {
            if (checking || cancelled || browser.CoreWebView2 == null || LoginCookie != null)
                return;
            checking = true;
            try
            {
                IReadOnlyList<CoreWebView2Cookie> cookies =
                    await browser.CoreWebView2.CookieManager.GetCookiesAsync(
                        "https://music.163.com/");
                CoreWebView2Cookie musicU = null;
                CoreWebView2Cookie csrf = null;
                if (cancelled || IsDisposed)
                    return;
                foreach (CoreWebView2Cookie cookie in cookies)
                {
                    if (string.Equals(cookie.Name, "MUSIC_U", StringComparison.OrdinalIgnoreCase)
                        && !string.IsNullOrWhiteSpace(cookie.Value))
                        musicU = cookie;
                    else if (string.Equals(cookie.Name, "__csrf", StringComparison.OrdinalIgnoreCase)
                        && !string.IsNullOrWhiteSpace(cookie.Value))
                        csrf = cookie;
                }
                if (musicU == null)
                    return;

                StringBuilder header = new StringBuilder();
                header.Append("MUSIC_U=").Append(musicU.Value);
                if (csrf != null)
                    header.Append("; __csrf=").Append(csrf.Value);
                LoginCookie = header.ToString();
                ErrorCode = 0;
                loginTimer.Stop();
                status.Text = "登录成功，正在保存登录状态...";
                Close();
            }
            catch (Exception)
            {
                // 页面跳转期间 CookieManager 可能暂时不可用，下一轮继续检查。
            }
            finally
            {
                checking = false;
            }
        }

        protected override void OnFormClosing(FormClosingEventArgs e)
        {
            if (LoginCookie == null && ErrorCode == 2)
                cancelled = true;
            loginTimer.Stop();
            base.OnFormClosing(e);
        }

        private void Fail(string message, int code)
        {
            ErrorMessage = message;
            ErrorCode = code;
            loginTimer.Stop();
            Close();
        }
    }
}
