<%
    // "How do you sign?" on every make-a-handover form. The submitter is in the sending team and
    // chooses: sign now with the button, draw a handwritten signature, or sign on their own phone.
%>
<div class="ph-signmethod">
    <span class="ph-signmethod-title">You sign as a sender:</span>
    <span class="ph-signmethod-options" role="radiogroup" aria-label="How do you sign?">
        <label class="ph-signmethod-opt" title="Your EMR login is your signature"><input type="radio" name="signMethod" value="button" checked/><span>&#10004; On submit</span></label>
        <label class="ph-signmethod-opt" title="A signature pad opens right after submitting"><input type="radio" name="signMethod" value="draw"/><span>&#9997; Draw</span></label>
        <label class="ph-signmethod-opt" title="A QR code opens right after submitting; sign on your phone with your own password"><input type="radio" name="signMethod" value="phone"/><span>&#128241; Phone</span></label>
    </span>
</div>
