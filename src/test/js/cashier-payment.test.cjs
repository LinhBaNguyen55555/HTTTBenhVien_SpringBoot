const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');

// Execute the real template script against an in-memory jQuery adapter.
// This checks the form state machine; it does not claim a browser layout test.
function form() {
    const html = fs.readFileSync(path.resolve(__dirname,
        '../../main/resources/templates/Areas/Admin/CashierWorkspace/Index.html'), 'utf8');
    const source = html.match(/<script id="cashier-payment"[^>]*>([\s\S]*?)<\/script>/)[1];
    const elements = new Map();
    const window = {};
    const document = {};
    function $(selector) {
        const key = selector === window ? 'window' : selector === document ? 'document' : selector;
        if (elements.has(key)) return elements.get(key);
        const values = {};
        const handlers = {};
        const state = {
            visible: false, handlers,
            val(value) { if (!arguments.length) return values.value; values.value = value; return this; },
            prop(name, value) { if (arguments.length === 1) return values[name]; values[name] = value; return this; },
            data(name, value) { if (arguments.length === 1) return values['data:' + name]; values['data:' + name] = value; return this; },
            text(value) { if (!arguments.length) return values.text; values.text = value; return this; },
            toggle(value) { this.visible = value; return this; },
            on(name, callback) { handlers[name] = callback; return this; },
            ready() { return this; },
            html() { return this; }, removeClass() { return this; }, addClass() { return this; },
            slideDown() { return this; }, slideUp() { return this; }, stop() { return this; }, modal() { return this; }
        };
        elements.set(key, state);
        return state;
    }
    const context = { $, window, document, Intl };
    vm.createContext(context);
    vm.runInContext(source, context);
    context.openPaymentModal(7, 'Bệnh nhân kiểm thử', 250000, 0, 0);
    return { $, context };
}

test('excess combined reductions show an error and prevent submission', () => {
    const { $, context } = form();
    $('#payBhytAmount').val(200000); $('#payDiscountAmount').val(50001);
    context.calculateFinalAmount();
    assert.equal($('#paymentReductionError').visible, true);
    assert.equal($('#btnSubmitPayment').prop('disabled'), true);
    let prevented = false;
    $('#modalPayment form').handlers.submit({ preventDefault() { prevented = true; } });
    assert.equal(prevented, true);
    assert.notEqual($('#modalPayment form').data('submitting'), true);
});

test('correcting reductions permits a fully covered invoice', () => {
    const { $, context } = form();
    $('#payBhytAmount').val(250001); context.calculateFinalAmount();
    assert.equal($('#btnSubmitPayment').prop('disabled'), true);
    $('#payBhytAmount').val(200000); $('#payDiscountAmount').val(50000);
    context.calculateFinalAmount();
    assert.equal($('#paymentReductionError').visible, false);
    assert.equal($('#btnSubmitPayment').prop('disabled'), false);
    assert.equal($('#payFinalAmountDisplay').text(), '0 đ');
});

test('negative reductions cannot be submitted', () => {
    const { $, context } = form();
    $('#payDiscountAmount').val(-1); context.calculateFinalAmount();
    assert.equal($('#btnSubmitPayment').prop('disabled'), true);
});

test('recalculation cannot unlock an in-flight duplicate submission', () => {
    const { $, context } = form();
    let firstPrevented = false;
    $('#modalPayment form').handlers.submit({ preventDefault() { firstPrevented = true; } });
    assert.equal(firstPrevented, false);
    assert.equal($('#modalPayment form').data('submitting'), true);
    context.calculateFinalAmount();
    assert.equal($('#btnSubmitPayment').prop('disabled'), true);
    let secondPrevented = false;
    $('#modalPayment form').handlers.submit({ preventDefault() { secondPrevented = true; } });
    assert.equal(secondPrevented, true);
    context.openPaymentModal(8, 'Bệnh nhân tiếp theo', 100000, 0, 0);
    assert.equal($('#modalPayment form').data('submitting'), false);
    assert.equal($('#btnSubmitPayment').prop('disabled'), false);
});