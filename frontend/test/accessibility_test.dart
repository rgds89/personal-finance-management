import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import 'support/app_harness.dart';

Future<void> expectAccessible(WidgetTester tester) async {
  await expectLater(tester, meetsGuideline(labeledTapTargetGuideline));
  await expectLater(tester, meetsGuideline(textContrastGuideline));
}

void main() {
  for (final brightness in Brightness.values) {
    group('tema ${brightness.name}', () {
      void useTheme(WidgetTester tester) {
        tester.platformDispatcher.platformBrightnessTestValue = brightness;
        addTearDown(tester.platformDispatcher.clearPlatformBrightnessTestValue);
      }

      for (final (profile, permissions) in [
        ('titular', titular),
        ('familiar', familiar),
      ]) {
        testWidgets('menu do $profile, recolhido e expandido', (tester) async {
          useTheme(tester);
          final semantics = tester.ensureSemantics();
          await pumpSignedIn(tester, permissions);
          expect(
            Theme.of(tester.element(find.byIcon(Icons.menu))).brightness,
            brightness,
          );

          await expectAccessible(tester);
          await tester.tap(find.byIcon(Icons.menu));
          await tester.pumpAndSettle();
          await expectAccessible(tester);
          semantics.dispose();
        });
      }

      testWidgets('Acesso negado', (tester) async {
        useTheme(tester);
        final semantics = tester.ensureSemantics();
        await pumpSignedIn(tester, familiar, location: '/cadastros');

        await expectAccessible(tester);
        semantics.dispose();
      });

      testWidgets('falha de entrada', (tester) async {
        useTheme(tester);
        final semantics = tester.ensureSemantics();
        await pumpApp(
          tester,
          location: '/?login-erro=x',
          overrides: [apiOverride(FakeApi())],
        );

        await expectAccessible(tester);
        semantics.dispose();
      });
    });
  }
}
