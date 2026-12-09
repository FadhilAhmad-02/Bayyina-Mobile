'use strict';
let model;
let labels;
const ready = (async () => {
    // CPU also works when the embedded engine is not drawing a visible canvas.
    await tf.setBackend('cpu');
    await tf.ready();
    labels = await (await fetch('model_labels.json')).json();
    model = await tf.loadGraphModel('model.json');
    BayyinaResult.ready();
})();
ready.catch(error => BayyinaResult.error(String(error)));
window.predictPhoto = async function (source) {
    let input, output;
    try {
        await ready;
        const picture = new Image();
        await new Promise((resolve, reject) => { picture.onload = resolve; picture.onerror = reject; picture.src = source; });
        // Match public/tf_model/model_script.js from the original project.
        input = tf.tidy(() => tf.image.resizeBilinear(tf.browser.fromPixels(picture), [96, 96]).toFloat().div(255).transpose([2, 0, 1]).expandDims(0));
        output = await model.executeAsync({ input }, 'Identity:0');
        const scores = await output.data();
        if (scores.length !== labels.length || !Array.from(scores).every(Number.isFinite)) throw new Error('Invalid model output');
        let best = 0;
        for (let i = 1; i < scores.length; i++) if (scores[i] > scores[best]) best = i;
        BayyinaResult.result(labels[best]);
    } catch (error) { BayyinaResult.error(String(error)); }
    finally { if (input) input.dispose(); if (output) tf.dispose(output); }
};
