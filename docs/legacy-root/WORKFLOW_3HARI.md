# Opsi 3 hari di workflow VIP

Di file workflow (.github/workflows/*.yml), bagian workflow_dispatch -> inputs -> hari,
jadikan seperti ini (tambahkan '3' di daftar options):

      hari:
        description: 'Masa berlaku (hari). 0 = permanen'
        required: true
        type: choice
        default: '7'
        options:
          - '0'
          - '3'
          - '7'
          - '14'
          - '30'

Opsi baru muncul di menu Run workflow. Langkah lain tidak perlu diubah selama
workflow membaca nilainya dari ${{ inputs.hari }}.
