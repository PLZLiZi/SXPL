#include <plz/plzbase.hpp>
#include <plz/sysutil.hpp>
#include <locator/locator.h>
#include <bypassuac/bypassuac.hpp>

// java 端先按固定名字建好命名管道，再把解出来的 helper 启动起来，这里连上去写。
// 不能用标准输出：RunAsAdmin 真正干活的是 CreateProcessWithTokenW 拉起的另一个进程，
// 那个接口不继承句柄，java 给的 stdout 管道过不来；也不能传参数，本 bypass 会把参数当命令执行。
// 所以管道名两边写死，谁也不传。

static void WriteToJavaPipe(const char* text, DWORD len) {
	if (!text || !len) return;
	// 管道已经由 java 建好并在等连接，这里直接打开往里面写
	HANDLE h = CreateFileA("\\\\.\\pipe\\sxpl", GENERIC_WRITE, 0, nullptr, OPEN_EXISTING, 0, nullptr);
	if (h == INVALID_HANDLE_VALUE) return;
	DWORD written = 0;
	WriteFile(h, text, len, &written, nullptr);
	CloseHandle(h);
}

int WinMain(
	_In_ HINSTANCE hInstance,
	_In_opt_ HINSTANCE hPrevInstance,
	_In_ LPSTR lpCmdLine,
	_In_ int nShowCmd
) {
	if (RunAsAdmin(false, false)) {
		auto loc = locator::GetDeviceLocation();
		if (loc.valid) {
			ostringstream oss;
			oss << loc.latitude << "\n" << loc.longitude;
			//使用pipe将输出写入java创建的pipe
			const string text = oss.str();
			WriteToJavaPipe(text.c_str(), (DWORD)text.size());
		}
	}
	return 0;
}