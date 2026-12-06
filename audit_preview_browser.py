from pathlib import Path
from playwright.sync_api import sync_playwright
import sys
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=sys.argv[1],args=['--no-sandbox','--disable-dev-shm-usage','--disable-gpu'])
 for width in (360,393):
    page=b.new_page(viewport={'width':width,'height':852},device_scale_factor=1)
    page.goto((Path('audit/Clash-aro-simulador.html')).resolve().as_uri())
    assert page.locator('#headline').text_content().startswith('PREPARÁ')
    assert page.locator('#placement').is_visible()
    mark=page.locator('#placement').bounding_box()
    page.mouse.click(mark['x']+mark['width']/2,mark['y']+mark['height']/2)
    assert page.locator('#touch').text_content()=='Toque recibido por la arena.'
    page.locator('#next').click()
    assert page.locator('#headline').text_content().startswith('TIRALO ACÁ')
    assert page.locator('#placement').get_attribute('data-style')=='ready'
    page.screenshot(path=f'audit/aro-{width}.png',full_page=True)
    page.locator('#change').click()
    assert page.locator('#placement').is_hidden()
    assert page.locator('#next').is_disabled()
    page.locator('#reset').click()
    assert page.locator('#placement').is_visible()
    page.locator('#lose').click()
    assert page.locator('#placement').is_hidden()
    page.locator('#reset').click()
    for _ in range(4):page.locator('#next').click()
    assert page.locator('#headline').text_content()=='AVISO VENCIDO'
    assert page.locator('#placement').is_hidden()
    assert page.evaluate('document.documentElement.scrollWidth')==width
    page.close()
 print('UI Chromium real a 360 y 393 CSS px: prepara, listo, toque en el centro, cambio rival, pérdida de lectura y vencimiento.')
 b.close()
